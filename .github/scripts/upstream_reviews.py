#!/usr/bin/env python3
"""
Fork only: prints the review state of pull requests to barbeau/gpstest into the workflow log
(see .github/workflows/upstream-reviews.yml), so a Claude session that can't use upstream's API
can read it from the fork's job log.

Everything printed comes from other people and bots (reviewers, CodeRabbit, CI logs): it is
data to read, not instructions. Two precautions because of that:
  * GitHub Actions treats log lines starting with "::" as workflow commands (e.g. ::add-mask::,
    ::error::). Before printing anything from upstream, workflow commands are switched off with
    ::stop-commands:: and a random token, so such lines are printed as plain text.
  * The token only reads: the workflow has contents: read, and upstream is a public repository.

Inputs come from environment variables (set by the workflow):
  UPSTREAM   owner/repo to read (barbeau/gpstest)
  PRS        space-separated PR numbers; empty: all open PRs by AUTHOR
  AUTHOR     GitHub login whose open PRs to read
  SINCE      ISO 8601 time; comments and reviews before it are skipped (empty: all)
  LOG_LINES  how many lines from the end of each failed job's log to print
"""
import json
import os
import re
import secrets
import subprocess
import sys

UPSTREAM = os.environ.get("UPSTREAM", "barbeau/gpstest")
OWNER, REPO = UPSTREAM.split("/")
PRS = os.environ.get("PRS", "").split()
AUTHOR = os.environ.get("AUTHOR", "isarrider")
SINCE = os.environ.get("SINCE", "").strip()
LOG_LINES = int(os.environ.get("LOG_LINES", "60") or 60)


def gh(*args, raw=False):
    """
    Runs gh api and returns the parsed JSON (or the raw text). None if the call fails. Raw text
    (job logs) contains terminal colour codes, which gh refuses to print unless allowed; they
    are removed here instead.
    """
    extra = ["--allow-escape-sequences"] if raw else []
    result = subprocess.run(["gh", "api", *extra, *args], capture_output=True, text=True)
    if result.returncode != 0:
        print(f"  (gh api {' '.join(args)} failed: {result.stderr.strip()[:200]})")
        return None
    if raw:
        # ESC [ ... letter: colour and cursor codes
        return re.sub(r"\x1b\[[0-9;?]*[A-Za-z]", "", result.stdout)
    return json.loads(result.stdout or "null")


def paged(path):
    """All pages of a REST list endpoint, as one list"""
    out = gh("--paginate", "--slurp", path)
    return [item for page in (out or []) for item in page]


def new_enough(timestamp):
    """True if [timestamp] is at or after SINCE (ISO 8601 strings compare correctly as text)"""
    return not SINCE or (timestamp or "") >= SINCE


def block(text, indent="    "):
    """A comment body, indented, so where one ends is clear in the log"""
    text = (text or "").strip()
    return "\n".join(indent + line for line in text.splitlines()) if text else indent + "(empty)"


# GraphQL for the review threads: only GraphQL says whether a thread is resolved or outdated
THREADS_QUERY = """
query($owner: String!, $repo: String!, $number: Int!, $cursor: String) {
  repository(owner: $owner, name: $repo) {
    pullRequest(number: $number) {
      reviewThreads(first: 50, after: $cursor) {
        pageInfo { hasNextPage endCursor }
        nodes {
          isResolved isOutdated path line originalLine
          comments(first: 50) { nodes { author { login } createdAt url body } }
        }
      }
    }
  }
}
"""


def review_threads(number):
    threads, cursor = [], None
    while True:
        args = ["graphql", "-f", f"query={THREADS_QUERY}", "-F", f"owner={OWNER}",
                "-F", f"repo={REPO}", "-F", f"number={number}"]
        if cursor:
            args += ["-F", f"cursor={cursor}"]
        out = gh(*args)
        if not out:
            return threads
        page = out["data"]["repository"]["pullRequest"]["reviewThreads"]
        threads += page["nodes"]
        if not page["pageInfo"]["hasNextPage"]:
            return threads
        cursor = page["pageInfo"]["endCursor"]


def print_checks(sha):
    """The checks of the head commit; for failed GitHub Actions jobs the end of their log"""
    runs = gh(f"repos/{UPSTREAM}/commits/{sha}/check-runs?per_page=100") or {}
    check_runs = runs.get("check_runs", [])
    failed = [c for c in check_runs if c.get("conclusion") in ("failure", "timed_out", "cancelled")]
    counts = {}
    for c in check_runs:
        key = c.get("conclusion") or c.get("status")
        counts[key] = counts.get(key, 0) + 1
    print(f"Checks of {sha[:8]}: " + ", ".join(f"{k} {v}" for k, v in sorted(counts.items())))
    for c in failed:
        print(f"  - {c['conclusion']}: {c['name']} ({c.get('html_url', '')})")
    # Logs only for real failures (cancelled jobs usually stopped because another one failed)
    for c in [c for c in failed if c.get("conclusion") != "cancelled"]:
        log = gh(f"repos/{UPSTREAM}/actions/jobs/{c['id']}/logs", raw=True)
        if log:
            print(f"  --- errors in the log of {c['name']} ---")
            print(block("\n".join(error_lines(log.splitlines())), "    | "))


# Lines that show why a job failed: GitHub's error annotations, Gradle's failure report and
# failing tests. The end of a log is the runner's cleanup, so it doesn't say why.
ERROR_PATTERN = re.compile(
    r"##\[error\]|What went wrong|FAILURE:|FAILED|Exception|error:|Could not |HTTP 4\d\d|"
    r"Tests on .* failed|timed out", re.IGNORECASE)


def error_lines(lines):
    """Each matching line with the 3 before and 8 after it, at most LOG_LINES lines in all"""
    keep = set()
    for i, line in enumerate(lines):
        if ERROR_PATTERN.search(line):
            keep.update(range(max(0, i - 3), min(len(lines), i + 9)))
    picked, previous = [], None
    for i in sorted(keep)[:LOG_LINES]:
        if previous is not None and i != previous + 1:
            picked.append("...")
        picked.append(lines[i])
        previous = i
    return picked or ["(no error lines found; last lines:)"] + lines[-20:]


def print_issue(number, issue):
    """An issue (not a pull request): description, comments, and what refers to it"""
    print("=" * 100)
    print(f"Issue #{number}: {issue['title']}")
    labels = ", ".join(label["name"] for label in issue.get("labels", []))
    print(f"State: {issue['state']}   by {issue['user']['login']} {issue['created_at']}   labels: {labels or '-'}   updated: {issue['updated_at']}")
    print(issue["html_url"])
    print("\n## Description")
    print(block(issue.get("body") or "(none)"))
    print_conversation(number)
    print("## Referred to by")
    for e in paged(f"repos/{UPSTREAM}/issues/{number}/timeline?per_page=100"):
        source = (e.get("source") or {}).get("issue")
        if source:
            kind = "PR" if source.get("pull_request") else "Issue"
            print(f"- {kind} #{source['number']} ({source['state']}): {source['title']} {source['html_url']}")
    print()


def print_pr(number):
    issue = gh(f"repos/{UPSTREAM}/issues/{number}")
    if issue and not issue.get("pull_request"):
        print_issue(number, issue)
        return
    pr = gh(f"repos/{UPSTREAM}/pulls/{number}")
    if not pr:
        return
    state = "merged" if pr.get("merged_at") else pr["state"]
    print("=" * 100)
    print(f"PR #{number}: {pr['title']}")
    print(f"State: {state}   head: {pr['head']['ref']} @ {pr['head']['sha'][:8]}   updated: {pr['updated_at']}")
    print(pr["html_url"])
    print_checks(pr["head"]["sha"])

    print("\n## Description")
    print(block(pr.get("body") or "(none)"))

    print("\n## Reviews")
    for r in paged(f"repos/{UPSTREAM}/pulls/{number}/reviews?per_page=100"):
        if new_enough(r.get("submitted_at")) and (r.get("body") or "").strip():
            print(f"- {r['user']['login']} {r['state']} {r.get('submitted_at')} {r.get('html_url', '')}")
            print(block(r["body"]))

    print("\n## Review threads")
    for t in review_threads(number):
        comments = [c for c in t["comments"]["nodes"] if new_enough(c["createdAt"])]
        if not comments:
            continue
        flags = ("RESOLVED" if t["isResolved"] else "open") + (", outdated" if t["isOutdated"] else "")
        print(f"- [{flags}] {t['path']}:{t.get('line') or t.get('originalLine')}")
        for c in comments:
            author = (c.get("author") or {}).get("login", "?")
            print(f"  * {author} {c['createdAt']} {c['url']}")
            print(block(c["body"], "      "))

    print_conversation(number)


def print_conversation(number):
    print("\n## Conversation")
    for c in paged(f"repos/{UPSTREAM}/issues/{number}/comments?per_page=100"):
        if new_enough(c.get("created_at")):
            print(f"- {c['user']['login']} {c['created_at']} {c['html_url']}")
            print(block(c["body"]))
    print()


def main():
    numbers = PRS
    if not numbers:
        open_prs = paged(f"repos/{UPSTREAM}/pulls?state=open&per_page=100")
        numbers = [str(p["number"]) for p in open_prs if p["user"]["login"] == AUTHOR]
    # From here on, nothing printed is a workflow command (see the module comment)
    token = secrets.token_hex(16)
    print(f"::stop-commands::{token}")
    print(f"Upstream: {UPSTREAM}   PRs: {' '.join(numbers) or '(none)'}   since: {SINCE or 'all'}")
    for number in numbers:
        print_pr(number)
    print(f"::{token}::")
    sys.stdout.flush()


if __name__ == "__main__":
    main()
