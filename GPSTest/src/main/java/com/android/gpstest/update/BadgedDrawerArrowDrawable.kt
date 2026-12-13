/*
 * Copyright (C) 2026 The GPSTest contributors
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.android.gpstest.update

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import androidx.appcompat.graphics.drawable.DrawerArrowDrawable
import androidx.core.content.ContextCompat
import com.android.gpstest.R

/**
 * Fork only (isarrider/gpstest): the menu button of the toolbar (the usual three lines, which turn
 * into an arrow while the side menu opens) with a green dot at its top right corner while a
 * newer build is available (see [ForkUpdateChecker]). Set on the ActionBarDrawerToggle in
 * NavigationDrawerFragment.
 */
class BadgedDrawerArrowDrawable(context: Context) : DrawerArrowDrawable(context) {

    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.update_dot)
    }

    /** Dot radius: 4 dp, like the dot on the sort icon of the Status screen */
    private val radius = 4f * context.resources.displayMetrics.density

    /** True while the dot shows */
    var showBadge = false
        set(value) {
            if (field != value) {
                field = value
                invalidateSelf()
            }
        }

    override fun draw(canvas: Canvas) {
        super.draw(canvas)
        if (!showBadge) return
        // Top right corner of the icon, inside its bounds so it isn't clipped
        val b = bounds
        canvas.drawCircle(b.right - radius, b.top + radius, radius, dotPaint)
    }
}
