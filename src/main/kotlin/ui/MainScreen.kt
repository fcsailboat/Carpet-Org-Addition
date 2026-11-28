package ui

import Publisher
import javafx.application.Application
import javafx.scene.Scene
import javafx.scene.control.Tab
import javafx.scene.control.TabPane
import javafx.scene.image.Image
import javafx.scene.layout.Priority
import javafx.scene.layout.VBox
import javafx.scene.layout.VBox.setVgrow
import javafx.scene.text.Font
import javafx.stage.Stage

class MainScreen : Application() {
    override fun start(stage: Stage) {
        val root = VBox()
        this.applyFontProfile(root)
        this.addTabPane(root)
        val scene = Scene(root, 1040.0, 720.0)
        stage.title = "Publisher"
        stage.scene = scene
        this.loadStylesheet(scene)
        this.loadIcons(stage)
        stage.show()
        stage.centerOnScreen()
    }

    private fun loadIcons(stage: Stage) {
        for (size in listOf(16, 32, 48, 64, 128, 256)) {
            val resource = MainScreen::class.java.getResource("/icons/publisher-$size.png")
            if (resource == null) {
                Publisher.LOGGER.warn("Missing icon: /icons/publisher-$size.png")
                continue
            }
            stage.icons.add(Image(resource.toExternalForm()))
        }
    }

    private fun applyFontProfile(root: VBox) {
        val families = Font.getFamilies()
        root.styleClass.add(
            if ("Noto Sans SC Medium" in families) "ui-font-medium" else "ui-font-fallback"
        )
    }

    private fun loadStylesheet(scene: Scene) {
        val resource = MainScreen::class.java.getResource("/css/style.css")
        if (resource == null) {
            Publisher.LOGGER.error("Failed to load CSS: resource '/css/style.css' not found")
        } else {
            scene.stylesheets.add(resource.toExternalForm())
        }
    }

    private fun addTabPane(box: VBox) {
        val tabPane = TabPane()
        tabPane.styleClass.add("main-tab-pane")
        setVgrow(tabPane, Priority.ALWAYS)
        tabPane.tabs.add(Tab("构建", BuildTab()))
        val publishTab = PublishTab()
        val publishTabItem = Tab("发布", publishTab)
        tabPane.tabs.add(publishTabItem)
        tabPane.tabs.add(Tab("合并分支", MergeBranchTab()))
        tabPane.tabs.add(Tab("推送", PushTab()))
        tabPane.selectionModel.selectedItemProperty().addListener { _, _, selected ->
            if (selected === publishTabItem) {
                publishTab.prepare()
            }
        }
        tabPane.tabClosingPolicy = TabPane.TabClosingPolicy.UNAVAILABLE
        tabPane.tabDragPolicy = TabPane.TabDragPolicy.REORDER
        box.children.add(tabPane)
    }
}
