package ui

import javafx.geometry.Pos
import javafx.geometry.VPos
import javafx.scene.control.Label
import javafx.scene.layout.ColumnConstraints
import javafx.scene.layout.GridPane
import javafx.scene.layout.Priority
import javafx.scene.layout.VBox

class PropertiesPanel : VBox(10.0) {
    private val empty = Label("未选择元素").apply {
        this.styleClass.add("property-empty")
        this.maxWidth = Double.MAX_VALUE
        this.alignment = Pos.CENTER
    }
    private val grid = GridPane()

    init {
        this.styleClass.add("properties-panel")
        this.maxWidth = Double.MAX_VALUE
        this.maxHeight = Double.MAX_VALUE
        this.grid.styleClass.add("property-grid")
        this.grid.maxWidth = Double.MAX_VALUE
        val names = ColumnConstraints()
        names.minWidth = 72.0
        names.prefWidth = 72.0
        val values = ColumnConstraints()
        values.hgrow = Priority.ALWAYS
        this.grid.columnConstraints.addAll(names, values)
        this.children.addAll(this.empty, this.grid)
        this.clear()
    }

    fun show(rows: List<Pair<String, String>>) {
        this.grid.children.clear()
        for ((index, row) in rows.withIndex()) {
            val name = Label(row.first)
            name.styleClass.add("property-name")
            name.minWidth = 72.0
            name.maxWidth = 72.0
            GridPane.setValignment(name, VPos.TOP)
            val value = Label(row.second)
            value.styleClass.add("property-value")
            value.isWrapText = true
            value.maxWidth = Double.MAX_VALUE
            GridPane.setValignment(value, VPos.TOP)
            this.grid.add(name, 0, index)
            this.grid.add(value, 1, index)
        }
        this.empty.isVisible = false
        this.empty.isManaged = false
        this.grid.isVisible = true
        this.grid.isManaged = true
    }

    fun clear() {
        this.empty.isVisible = true
        this.empty.isManaged = true
        this.grid.isVisible = false
        this.grid.isManaged = false
    }
}
