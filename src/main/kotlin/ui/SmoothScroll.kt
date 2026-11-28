package ui

import javafx.animation.*
import javafx.beans.property.DoubleProperty
import javafx.scene.control.ScrollPane
import javafx.scene.input.ScrollEvent
import javafx.util.Duration

object SmoothScroll {
    internal const val VIEWPORT_FRACTION = 0.25
    internal const val MIN_VIEWPORT_FRACTION = 0.05
    internal const val MIN_ROWS = 4.0
    private const val BASE_INTERVAL_SECONDS = 0.12
    private const val MIN_INTERVAL_SECONDS = 0.016
    private const val MAX_SPEED_FACTOR = 3.0
    private const val BASE_DURATION_MS = 160.0
    private const val MIN_DURATION_MS = 40.0
    private const val MAX_DURATION_MS = 100.0

    internal class Target(
        val valueProperty: DoubleProperty,
        val min: Double,
        val max: Double,
        val step: (notches: Double) -> Double
    )

    internal class Animator(
        private val resolveTarget: () -> Target?
    ) {
        private var animation: Timeline? = null
        private var lastScrollNanos = 0L
        private var scrollTarget = 0.0

        fun handle(deltaY: Double): Boolean {
            if (deltaY == 0.0) {
                return false
            }
            val target = this.resolveTarget() ?: return false

            val now = System.nanoTime()
            val interval = if (this.lastScrollNanos == 0L) {
                1.0
            } else {
                (now - this.lastScrollNanos) / 1_000_000_000.0
            }
            this.lastScrollNanos = now

            val speedFactor = (BASE_INTERVAL_SECONDS / interval.coerceAtLeast(MIN_INTERVAL_SECONDS))
                .coerceIn(1.0, MAX_SPEED_FACTOR)

            if (this.animation?.status != Animation.Status.RUNNING) {
                this.scrollTarget = target.valueProperty.value
            }
            val notches = deltaY / 40.0
            val step = target.step(notches) * speedFactor
            this.scrollTarget = (this.scrollTarget - step).coerceIn(target.min, target.max)

            this.animation?.stop()
            this.animation = Timeline(
                KeyFrame(
                    Duration.millis((BASE_DURATION_MS / speedFactor).coerceIn(MIN_DURATION_MS, MAX_DURATION_MS)),
                    KeyValue(target.valueProperty, this.scrollTarget, Interpolator.EASE_OUT)
                )
            ).apply {
                this.play()
            }
            return true
        }
    }

    fun install(scrollPane: ScrollPane) {
        val animator = Animator {
            val contentHeight = scrollPane.content?.boundsInLocal?.height ?: 0.0
            val viewportHeight = scrollPane.viewportBounds.height
            val visibleFraction = if (contentHeight > 0.0) {
                (viewportHeight / contentHeight).coerceIn(MIN_VIEWPORT_FRACTION, 1.0)
            } else {
                MIN_VIEWPORT_FRACTION
            }
            Target(
                scrollPane.vvalueProperty(),
                scrollPane.vmin,
                scrollPane.vmax
            ) { notches ->
                notches * visibleFraction * VIEWPORT_FRACTION
            }
        }

        scrollPane.addEventFilter(ScrollEvent.SCROLL) { event ->
            if (animator.handle(event.deltaY)) {
                event.consume()
            }
        }
    }
}
