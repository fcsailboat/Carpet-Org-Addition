package ui

import javafx.scene.control.Alert
import javafx.scene.control.Dialog
import javafx.scene.control.Label
import javafx.scene.image.Image
import javafx.scene.layout.Region
import javafx.stage.Stage

object DialogStyler {
    private const val STYLESHEET = "/css/style.css"

    fun apply(dialog: Dialog<*>) {
        val pane = dialog.dialogPane
        val resource = DialogStyler::class.java.getResource(STYLESHEET)
        if (resource != null) {
            val url = resource.toExternalForm()
            if (url !in pane.stylesheets) {
                pane.stylesheets.add(url)
            }
        }
        if ("app-dialog" !in pane.styleClass) {
            pane.styleClass.add("app-dialog")
        }
        if (pane.contentText.isNullOrBlank()) {
            val content = pane.content
            if (content == null || (content is Label && content.text.isNullOrBlank())) {
                val placeholder = Region()
                placeholder.minHeight = 0.0
                placeholder.prefHeight = 0.0
                placeholder.maxHeight = 0.0
                placeholder.maxWidth = Double.MAX_VALUE
                pane.content = placeholder
            }
        }
        pane.minWidth = 420.0

        if (dialog is Alert) {
            dialog.graphic = null
            val prefix = when (dialog.alertType) {
                Alert.AlertType.INFORMATION -> "dialog-info"
                Alert.AlertType.CONFIRMATION -> "dialog-confirmation"
                Alert.AlertType.WARNING -> "dialog-warning"
                Alert.AlertType.ERROR -> "dialog-error"
                else -> return
            }
            val icons = listOf(16, 32, 64).mapNotNull { size ->
                DialogStyler::class.java.getResource("/icons/$prefix-$size.png")
                    ?.let { Image(it.toExternalForm()) }
            }
            if (icons.isNotEmpty()) {
                val applyIcons = {
                    (pane.scene?.window as? Stage)?.icons?.setAll(icons)
                }
                dialog.setOnShowing { applyIcons() }
                dialog.setOnShown { applyIcons() }
            }
        }
    }
}
