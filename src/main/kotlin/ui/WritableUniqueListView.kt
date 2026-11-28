package ui

import javafx.collections.FXCollections
import javafx.collections.ListChangeListener
import javafx.collections.ObservableList
import javafx.geometry.Pos
import javafx.scene.control.*
import javafx.scene.input.ScrollEvent
import javafx.scene.layout.Priority
import javafx.scene.layout.VBox
import javafx.scene.text.TextAlignment
import javafx.util.Callback
import java.util.function.Predicate

class WritableUniqueListView<T> : VBox(), Iterable<T> {
    private val observableList: ObservableList<T> = FXCollections.observableArrayList()
    private val listView: ListView<T> = ListView(this.observableList)
    private val deduplicator = HashSet<T>()
    val contextMenu: ContextMenu
        get() {
            val view = this.listView
            if (view.contextMenu == null) {
                view.contextMenu = ContextMenu()
            }
            return view.contextMenu
        }
    var selectionModel: MultipleSelectionModel<T>?
        get() = this.listView.selectionModel
        set(value) {
            this.listView.selectionModel = value
        }
    var cellFactory: Callback<ListView<T>, ListCell<T>>
        get() = this.listView.cellFactory
        set(value) {
            this.listView.cellFactory = value
        }
    var sorter: Comparator<T>? = null
    val size: Int get() = this.observableList.size
    private val scrollAnimator = SmoothScroll.Animator {
        val scrollBar = this.listView.lookup(".scroll-bar:vertical") as? ScrollBar
        if (scrollBar == null || !scrollBar.isVisible) {
            null
        } else {
            SmoothScroll.Target(
                scrollBar.valueProperty(),
                scrollBar.min,
                scrollBar.max
            ) { notches ->
                val viewport = scrollBar.visibleAmount.coerceAtLeast(SmoothScroll.MIN_VIEWPORT_FRACTION)
                val totalItems = this.observableList.size.coerceAtLeast(1)
                maxOf(
                    notches * viewport * SmoothScroll.VIEWPORT_FRACTION,
                    notches * SmoothScroll.MIN_ROWS / totalItems
                )
            }
        }
    }

    init {
        this.children.add(this.listView)
        this.listView.minHeight = 0.0
        this.listView.maxWidth = Double.MAX_VALUE
        setVgrow(this.listView, Priority.ALWAYS)
        this.listView.addEventFilter(ScrollEvent.SCROLL) { event ->
            if (this.scrollAnimator.handle(event.deltaY)) {
                event.consume()
            }
        }
    }

    fun setPlaceholder(text: String) {
        val label = Label(text)
        label.styleClass.add("list-placeholder")
        label.isWrapText = true
        label.maxWidth = 280.0
        label.alignment = Pos.CENTER
        label.textAlignment = TextAlignment.CENTER
        this.listView.placeholder = label
    }

    fun add(element: T) {
        if (this.deduplicator.add(element)) {
            this.observableList.add(element)
            if (this.sorter != null) {
                FXCollections.sort(this.observableList, this.sorter)
            }
        }
    }

    fun addAll(elements: Collection<T>) {
        val list = ArrayList<T>(elements.size)
        for (element in elements) {
            if (this.deduplicator.add(element)) {
                list.add(element)
            }
        }
        this.observableList.addAll(list)
        if (this.sorter != null) {
            FXCollections.sort(this.observableList, this.sorter)
        }
    }

    operator fun get(index: Int): T {
        return this.observableList[index]
    }

    fun clear() {
        this.deduplicator.clear()
        this.observableList.clear()
    }

    operator fun contains(element: T): Boolean {
        return element in this.deduplicator
    }

    fun addListChangeListener(listener: ListChangeListener<T>) {
        this.observableList.addListener(listener)
    }

    fun addContextMenu(item: MenuItem) {
        this.contextMenu.items.add(item)
    }

    fun remove(element: T) {
        if (this.observableList.remove(element)) {
            this.deduplicator.remove(element)
        }
    }

    fun toList(): List<T> {
        return this.observableList.toList()
    }

    fun isEmpty(): Boolean {
        return this.observableList.isEmpty()
    }

    fun removeIf(predicate: Predicate<T>) {
        this.deduplicator.removeIf(predicate)
        this.observableList.removeIf(predicate)
    }

    fun sort() {
        if (this.sorter != null) {
            FXCollections.sort(this.observableList, this.sorter)
        }
    }

    fun sort(comparator: Comparator<T>) {
        FXCollections.sort(this.observableList, comparator)
    }

    override fun iterator(): Iterator<T> {
        return this.observableList.iterator()
    }
}
