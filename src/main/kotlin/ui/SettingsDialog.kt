package ui

import AppConfiguration
import JavaDependRule
import MixinAuditTarget
import StagingConflictStrategy
import javafx.collections.FXCollections
import javafx.event.ActionEvent
import javafx.geometry.Insets
import javafx.scene.Node
import javafx.scene.control.*
import javafx.scene.layout.BorderPane
import javafx.scene.layout.HBox
import javafx.scene.layout.Priority
import javafx.scene.layout.VBox
import javafx.stage.DirectoryChooser
import javafx.stage.Modality
import javafx.stage.Window
import javafx.util.StringConverter
import meta.VersionFormats
import publish.MinecraftVersion
import java.awt.Desktop
import java.io.File
import java.nio.file.Path

class SettingsDialog(private val owner: Window) {
    fun showAndWait(): Boolean {
        val dialog = Dialog<Boolean>()
        dialog.initOwner(this.owner)
        dialog.initModality(Modality.APPLICATION_MODAL)
        dialog.title = "设置"
        dialog.isResizable = true

        fun dialogOwner(): Window {
            return dialog.dialogPane.scene?.window ?: this.owner
        }

        val workingDirectoryField = TextField(AppConfiguration.getDefaultWorkingDirectory().absolutePath).apply {
            this.isEditable = false
            this.styleClass.add("settings-readonly-field")
        }
        val tokenDisplay = TextField(maskToken(AppConfiguration.getToken(), 16)).apply {
            this.isEditable = false
            this.styleClass.addAll("settings-readonly-field", "token-display")
            this.maxWidth = Double.MAX_VALUE
        }
        val selectionField = TextField(AppConfiguration.getDefaultSelectionVersions().joinToString(", "))
        val githubUsernameField = TextField(AppConfiguration.getGithubUsername()).apply {
            this.maxWidth = Double.MAX_VALUE
        }
        val githubTokenDisplay = TextField(maskToken(AppConfiguration.getGithubToken(), 12)).apply {
            this.isEditable = false
            this.styleClass.addAll("settings-readonly-field", "token-display")
            this.maxWidth = Double.MAX_VALUE
        }

        val javaRows = ArrayList<JavaPathRow>()
        val javaRowsBox = VBox(8.0)
        javaRowsBox.maxWidth = Double.MAX_VALUE
        val javaDependRows = ArrayList<JavaDependRow>()
        val javaVersionChoices = FXCollections.observableArrayList<Int>()
        val javaDependsBox = VBox(8.0)
        javaDependsBox.maxWidth = Double.MAX_VALUE

        fun refreshJavaVersionChoices() {
            val selected = javaDependRows.map { it.javaVersionBox.value }
            val versions = javaRows.mapNotNull { it.versionField.text.trim().toIntOrNull() }
                .filter { it > 0 }
                .distinct()
                .sorted()
            javaVersionChoices.setAll(versions)
            javaDependRows.forEachIndexed { index, row ->
                val value = selected.getOrNull(index)
                row.javaVersionBox.value = value?.takeIf { it in javaVersionChoices }
            }
        }

        fun addJavaRow(version: String, path: String) {
            val versionField = TextField(version)
            versionField.prefWidth = 64.0
            versionField.maxWidth = 64.0
            versionField.promptText = "版本"
            versionField.textProperty().addListener { _, _, _ -> refreshJavaVersionChoices() }
            val pathField = TextField(path)
            pathField.promptText = "JAVA_HOME"
            pathField.maxWidth = Double.MAX_VALUE
            val browse = Button("浏览...")
            val remove = Button("移除")
            val row = HBox(8.0)
            row.children.addAll(Label("Java"), versionField, pathField, browse, remove)
            row.maxWidth = Double.MAX_VALUE
            HBox.setHgrow(pathField, Priority.ALWAYS)
            val javaRow = JavaPathRow(versionField, pathField, row)
            javaRows.add(javaRow)
            javaRowsBox.children.add(row)
            browse.setOnAction {
                this.chooseDirectory(pathField, "选择Java路径", dialogOwner())
            }
            remove.setOnAction {
                javaRows.remove(javaRow)
                javaRowsBox.children.remove(row)
                refreshJavaVersionChoices()
            }
            refreshJavaVersionChoices()
        }

        val javaPaths = AppConfiguration.getJavaPaths().entries.sortedBy {
            it.key.removePrefix("java_").toIntOrNull() ?: Int.MAX_VALUE
        }
        for ((key, path) in javaPaths) {
            val version = if (key.startsWith("java_")) key.removePrefix("java_") else key
            addJavaRow(version, path.toAbsolutePath().normalize().toString())
        }

        val addJavaButton = Button("添加Java版本")
        addJavaButton.setOnAction {
            addJavaRow("", "")
            javaRows.lastOrNull()?.versionField?.requestFocus()
        }
        val javaControls = VBox(8.0)
        javaControls.children.addAll(javaRowsBox, addJavaButton)
        javaControls.maxWidth = Double.MAX_VALUE

        fun addJavaDependRow(expression: String, javaVersion: Int?) {
            val expressionField = TextField(expression)
            expressionField.promptText = "例如26.1+或1.20.5-1.21.11"
            expressionField.maxWidth = Double.MAX_VALUE
            val javaVersionBox = ComboBox(javaVersionChoices)
            javaVersionBox.prefWidth = 90.0
            javaVersionBox.maxWidth = 90.0
            javaVersionBox.promptText = "Java"
            val remove = Button("移除")
            val row = HBox(8.0)
            row.children.addAll(expressionField, javaVersionBox, remove)
            row.maxWidth = Double.MAX_VALUE
            HBox.setHgrow(expressionField, Priority.ALWAYS)
            val dependRow = JavaDependRow(expressionField, javaVersionBox, row)
            javaDependRows.add(dependRow)
            javaDependsBox.children.add(row)
            remove.setOnAction {
                javaDependRows.remove(dependRow)
                javaDependsBox.children.remove(row)
            }
            if (javaVersion != null) {
                javaVersionBox.value = javaVersion
            }
        }

        for ((expression, javaVersion) in AppConfiguration.getJavaDepends()) {
            addJavaDependRow(expression, javaVersion)
        }
        val addJavaDependButton = Button("添加依赖规则")
        addJavaDependButton.setOnAction {
            addJavaDependRow("", null)
            javaDependRows.lastOrNull()?.expressionField?.requestFocus()
        }
        refreshJavaVersionChoices()
        val javaDependControls = VBox(8.0)
        javaDependControls.children.addAll(javaDependsBox, addJavaDependButton)
        javaDependControls.maxWidth = Double.MAX_VALUE

        val workingDirectoryBrowse = Button("浏览...")
        workingDirectoryBrowse.setOnAction {
            this.chooseDirectory(workingDirectoryField, "选择工作目录", dialogOwner())
        }
        val workingDirectoryBox = HBox(8.0)
        workingDirectoryBox.children.addAll(workingDirectoryField, workingDirectoryBrowse)
        HBox.setHgrow(workingDirectoryField, Priority.ALWAYS)
        workingDirectoryBox.maxWidth = Double.MAX_VALUE

        val stagingDirectoryField = TextField(AppConfiguration.getStaging().absolutePath).apply {
            this.isEditable = false
            this.styleClass.add("settings-readonly-field")
        }
        val archiveDirectoryField = TextField(AppConfiguration.getArchive().absolutePath).apply {
            this.isEditable = false
            this.styleClass.add("settings-readonly-field")
        }

        fun directoryBox(field: TextField, title: String): HBox {
            val browse = Button("浏览...")
            browse.setOnAction {
                this.chooseDirectory(field, title, dialogOwner())
            }
            val box = HBox(8.0)
            box.children.addAll(field, browse)
            HBox.setHgrow(field, Priority.ALWAYS)
            box.maxWidth = Double.MAX_VALUE
            return box
        }

        val stagingDirectoryBox = directoryBox(stagingDirectoryField, "选择暂存区目录")
        val archiveDirectoryBox = directoryBox(archiveDirectoryField, "选择归档目录")

        val defaultSkipTestsCheckBox = CheckBox("默认跳过单元测试").apply {
            this.isSelected = AppConfiguration.getDefaultSkipTests()
        }
        val restoreBranchAfterTestCheckBox = CheckBox("测试结束后恢复原分支").apply {
            this.isSelected = AppConfiguration.isRestoreBranchAfterTest()
        }
        val stagingConflictStrategyBox = ComboBox(
            FXCollections.observableArrayList(StagingConflictStrategy.entries)
        ).apply {
            this.converter = object : StringConverter<StagingConflictStrategy>() {
                override fun toString(strategy: StagingConflictStrategy?): String {
                    return strategy?.displayName ?: ""
                }

                override fun fromString(string: String?): StagingConflictStrategy? {
                    return StagingConflictStrategy.entries.firstOrNull { it.displayName == string }
                }
            }
            this.value = AppConfiguration.getStagingConflictStrategy()
            this.maxWidth = Double.MAX_VALUE
        }
        val mixinAuditTargetBox = ComboBox(
            FXCollections.observableArrayList(MixinAuditTarget.entries)
        ).apply {
            this.converter = object : StringConverter<MixinAuditTarget>() {
                override fun toString(target: MixinAuditTarget?): String {
                    return target?.displayName ?: ""
                }

                override fun fromString(string: String?): MixinAuditTarget? {
                    return MixinAuditTarget.entries.firstOrNull { it.displayName == string }
                }
            }
            this.value = AppConfiguration.getMixinAuditTarget()
            this.maxWidth = Double.MAX_VALUE
        }
        val autoArchiveAfterPublishCheckBox = CheckBox("发布成功后自动归档暂存区文件").apply {
            this.isSelected = AppConfiguration.isAutoArchiveAfterPublish()
        }

        val selectionHint = Label("多个版本用英文逗号分隔，例如26.1, 26.2")
        selectionHint.styleClass.add("settings-card-desc")
        val selectionBox = VBox(4.0)
        selectionBox.children.addAll(selectionField, selectionHint)
        selectionField.maxWidth = Double.MAX_VALUE
        selectionBox.maxWidth = Double.MAX_VALUE

        fun openConfigFile() {
            val configFile = AppConfiguration.getConfigFile().absoluteFile
            try {
                Desktop.getDesktop().open(configFile)
            } catch (e: Exception) {
                val alert = Alert(Alert.AlertType.ERROR)
                alert.title = "无法打开配置文件"
                alert.headerText = "请检查系统默认程序设置"
                alert.contentText = e.message ?: configFile.absolutePath
                alert.initOwner(dialogOwner())
                DialogStyler.apply(alert)
                alert.showAndWait()
            }
        }

        val openConfigButton = Button("打开配置文件")
        openConfigButton.setOnAction { openConfigFile() }

        val tokenBox = HBox(8.0)
        val editConfigButton = Button("编辑")
        editConfigButton.tooltip = Tooltip("在配置文件中编辑")
        editConfigButton.setOnAction { openConfigFile() }
        tokenBox.children.addAll(tokenDisplay, editConfigButton)
        HBox.setHgrow(tokenDisplay, Priority.ALWAYS)
        tokenBox.maxWidth = Double.MAX_VALUE

        val editGithubConfigButton = Button("编辑")
        editGithubConfigButton.tooltip = Tooltip("在配置文件中编辑")
        editGithubConfigButton.setOnAction { openConfigFile() }
        val githubTokenBox = HBox(8.0)
        githubTokenBox.children.addAll(githubTokenDisplay, editGithubConfigButton)
        HBox.setHgrow(githubTokenDisplay, Priority.ALWAYS)
        githubTokenBox.maxWidth = Double.MAX_VALUE
        val githubAuthBox = VBox(8.0)
        githubAuthBox.children.addAll(
            VBox(4.0, Label("用户名"), githubUsernameField),
            VBox(4.0, Label("Token"), githubTokenBox)
        )
        githubAuthBox.maxWidth = Double.MAX_VALUE

        val generalPage = this.page(
            "常规",
            this.card("工作目录", "构建、合并和推送使用此目录。", workingDirectoryBox),
            this.card("暂存区目录", "构建产物先写入此目录。", stagingDirectoryBox),
            this.card("归档目录", "归档的文件会被移动到这里。", archiveDirectoryBox),
            this.card("默认勾选版本", "打开构建或合并页时默认勾选的版本。", selectionBox),
            this.card(
                "配置文件",
                "打开config.json查看或编辑完整配置；Modrinth Token、GitHub Token等未在设置窗口中直接编辑的内容可在这里修改，修改后需重启Publisher生效。",
                openConfigButton
            ),
            this.card(
                "Git认证",
                "仅用于HTTPS推送；Token只读显示，修改请点击“编辑”打开config.json，修改后需重启Publisher生效；需具备仓库contents写权限。",
                githubAuthBox
            )
        )
        val buildPage = this.page(
            "构建",
            this.card("构建选项", "构建页仍可临时修改是否跳过测试。", defaultSkipTestsCheckBox),
            this.card("暂存区冲突", "构建前暂存区有文件时如何处理。", stagingConflictStrategyBox),
            this.card(
                "游戏测试",
                "启动游戏测试结束后是否切回启动前的分支。",
                restoreBranchAfterTestCheckBox
            )
        )
        val mergePage = this.page(
            "合并",
            this.card(
                "Mixin审查",
                "合并完成后选择审查运行在客户端还是服务端；任务不存在时直接失败。",
                mixinAuditTargetBox
            )
        )
        val publishPage = this.page(
            "发布",
            this.card(
                "Modrinth Token",
                "只读显示；修改请点击“编辑配置文件”，保存后需重启Publisher生效。",
                tokenBox
            ),
            this.card(
                "发布后处理",
                "仅在整个发布成功后移动暂存区文件。",
                autoArchiveAfterPublishCheckBox
            )
        )
        val environmentPage = this.page(
            "环境",
            this.card("Java版本", "为需要构建或合并的Java版本配置JAVA_HOME。", javaControls),
            this.card(
                "Java依赖映射",
                "java_depends：Minecraft版本表达式 → Java版本；保存时自动排序，重叠规则会拒绝保存。",
                javaDependControls
            )
        )
        val javaNote = Label("表达式支持：1.20.4-、1.20.5-1.21.11、26.1+。未覆盖的已知游戏版本会在保存时提示。")
        javaNote.styleClass.add("settings-note")
        javaNote.isWrapText = true
        environmentPage.children.add(javaNote)

        val pages = arrayOf(generalPage, buildPage, mergePage, publishPage, environmentPage)
        val nav: ListView<String> = ListView(
            FXCollections.observableArrayList("常规", "构建", "合并", "发布", "环境")
        )
        nav.styleClass.add("settings-nav")
        nav.prefWidth = 170.0
        nav.minWidth = 170.0
        nav.maxWidth = 170.0
        nav.fixedCellSize = 38.0

        val scroll = ScrollPane()
        scroll.isFitToWidth = true
        scroll.hbarPolicy = ScrollPane.ScrollBarPolicy.NEVER
        scroll.styleClass.add("settings-scroll")
        scroll.content = pages[0]
        SmoothScroll.install(scroll)
        VBox.setVgrow(scroll, Priority.ALWAYS)
        nav.selectionModel.selectedIndexProperty().addListener { _, _, newValue ->
            val index = newValue?.toInt() ?: return@addListener
            if (index in pages.indices) {
                scroll.content = pages[index]
            }
        }
        nav.selectionModel.select(0)

        val errorLabel = Label()
        errorLabel.styleClass.add("settings-error")
        errorLabel.isWrapText = true
        errorLabel.maxWidth = Double.MAX_VALUE
        errorLabel.padding = Insets(0.0, 20.0, 8.0, 20.0)
        errorLabel.isVisible = false
        errorLabel.isManaged = false

        val right = VBox(6.0)
        right.styleClass.add("settings-content")
        right.children.addAll(scroll, errorLabel)
        VBox.setVgrow(scroll, Priority.ALWAYS)

        val root = BorderPane()
        root.styleClass.add("settings-root")
        root.left = nav
        root.center = right
        root.prefWidth = 820.0
        root.prefHeight = 520.0
        dialog.dialogPane.content = root
        dialog.dialogPane.prefWidth = 840.0
        dialog.dialogPane.prefHeight = 560.0
        dialog.dialogPane.styleClass.add("settings-dialog")
        SettingsDialog::class.java.getResource("/css/style.css")?.let {
            dialog.dialogPane.stylesheets.add(it.toExternalForm())
        }

        fun fail(message: String): SettingsData? {
            errorLabel.text = message
            errorLabel.isVisible = true
            errorLabel.isManaged = true
            return null
        }

        fun collect(): SettingsData? {
            val workingDirectory = File(workingDirectoryField.text.trim())
            if (!workingDirectory.isDirectory) {
                return fail("工作目录不存在：${workingDirectoryField.text}")
            }
            val stagingDirectory = File(stagingDirectoryField.text.trim()).absoluteFile.normalize()
            if (!stagingDirectory.isDirectory) {
                return fail("暂存区目录不存在：${stagingDirectoryField.text}")
            }
            val archiveDirectory = File(archiveDirectoryField.text.trim()).absoluteFile.normalize()
            if (!archiveDirectory.isDirectory) {
                return fail("归档目录不存在：${archiveDirectoryField.text}")
            }
            if (stagingDirectory.toPath() == archiveDirectory.toPath()) {
                return fail("暂存区目录和归档目录不能相同。")
            }
            val selectionVersions = selectionField.text.split(",")
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinct()
            val invalidVersion = selectionVersions.firstOrNull {
                VersionFormats.parse(it) == VersionFormats.INVALID
            }
            if (invalidVersion != null) {
                return fail("默认勾选版本不合法：$invalidVersion")
            }
            val githubUsername = githubUsernameField.text.trim().ifBlank { "x-access-token" }
            if (javaRows.isEmpty()) {
                return fail("至少需要配置一个Java版本。")
            }
            val javaVersions = HashSet<Int>()
            val paths = LinkedHashMap<String, Path>()
            for ((versionField, pathField) in javaRows) {
                val version = versionField.text.trim()
                if (version.isEmpty()) {
                    return fail("Java版本不能为空。")
                }
                if (!version.matches(Regex("\\d+"))) {
                    return fail("Java版本必须是数字：${versionField.text}")
                }
                val number = version.toIntOrNull()
                    ?: return fail("Java版本不合法：$version")
                if (number <= 0) {
                    return fail("Java版本必须大于0：$version")
                }
                if (!javaVersions.add(number)) {
                    return fail("Java版本重复：$number")
                }
                val pathText = pathField.text.trim()
                if (pathText.isEmpty()) {
                    return fail("Java ${number}的路径不能为空。")
                }
                val file = File(pathText)
                if (!file.isDirectory) {
                    return fail("Java路径不存在：$pathText")
                }
                paths["java_$number"] = file.toPath().toAbsolutePath().normalize()
            }

            val parsedRules = ArrayList<DependRule>()
            for ((expressionField, javaVersionBox) in javaDependRows) {
                val expression = expressionField.text.trim()
                if (expression.isEmpty()) {
                    return fail("java_depends的版本表达式不能为空。")
                }
                val rule = try {
                    JavaDependRule.parse(expression)
                } catch (e: IllegalArgumentException) {
                    return fail(e.message ?: "无法解析版本表达式：$expression")
                }
                val javaVersion = javaVersionBox.value
                    ?: return fail("请为规则“$expression”选择Java版本。")
                if (javaVersion !in javaVersions) {
                    return fail("规则“$expression”引用的Java ${javaVersion}没有配置JAVA_HOME。")
                }
                parsedRules.add(DependRule(rule, javaVersion))
            }

            val sortedRules = parsedRules.sortedWith { left, right ->
                compareRules(left.rule, right.rule)
            }
            for (i in sortedRules.indices) {
                for (j in i + 1 until sortedRules.size) {
                    if (sortedRules[i].rule.overlaps(sortedRules[j].rule)) {
                        return fail(
                            "java_depends规则重叠：${sortedRules[i].rule.expression}和${sortedRules[j].rule.expression}"
                        )
                    }
                }
            }

            val javaDepends = LinkedHashMap<String, Int>()
            for ((rule, javaVersion) in sortedRules) {
                javaDepends[rule.expression] = javaVersion
            }

            val uncovered = this.findUncoveredVersions(sortedRules.map { it.rule })
            if (uncovered.isNotEmpty()) {
                val alert = Alert(Alert.AlertType.WARNING)
                alert.title = "java_depends未覆盖全部版本"
                alert.headerText = "以下Minecraft版本没有匹配的规则："
                alert.contentText = uncovered.joinToString("\n") +
                        "\n\n如果其中有需要构建的版本，请补充规则；仍要保存吗？"
                alert.initOwner(dialogOwner())
                DialogStyler.apply(alert)
                alert.buttonTypes.setAll(ButtonType.OK, ButtonType.CANCEL)
                val result = alert.showAndWait().orElse(ButtonType.CANCEL)
                if (result != ButtonType.OK) {
                    return null
                }
            }

            val stagingConflictStrategy = stagingConflictStrategyBox.value
                ?: StagingConflictStrategy.ASK_EVERY_TIME
            val mixinAuditTarget = mixinAuditTargetBox.value
                ?: MixinAuditTarget.CLIENT
            return SettingsData(
                workingDirectory,
                selectionVersions,
                paths,
                javaDepends,
                githubUsername,
                stagingDirectory,
                archiveDirectory,
                defaultSkipTestsCheckBox.isSelected,
                stagingConflictStrategy,
                mixinAuditTarget,
                autoArchiveAfterPublishCheckBox.isSelected,
                restoreBranchAfterTestCheckBox.isSelected
            )
        }

        val saveType = ButtonType("保存", ButtonBar.ButtonData.OK_DONE)
        val cancelType = ButtonType("取消", ButtonBar.ButtonData.CANCEL_CLOSE)
        dialog.dialogPane.buttonTypes.addAll(saveType, cancelType)
        dialog.dialogPane.lookupButton(saveType).addEventFilter(ActionEvent.ACTION) { event ->
            val data = collect()
            if (data == null) {
                event.consume()
            } else {
                try {
                    AppConfiguration.saveSettings(
                        data.workingDirectory,
                        data.selectionVersions,
                        data.javaPaths,
                        data.javaDepends,
                        data.githubUsername,
                        data.stagingDirectory,
                        data.archiveDirectory,
                        data.defaultSkipTests,
                        data.stagingConflictStrategy,
                        data.mixinAuditTarget,
                        data.autoArchiveAfterPublish,
                        data.restoreBranchAfterTest
                    )
                } catch (e: Exception) {
                    errorLabel.text = "保存失败：${e.message}"
                    errorLabel.isVisible = true
                    errorLabel.isManaged = true
                    event.consume()
                }
            }
        }
        (dialog.dialogPane.lookupButton(saveType) as? Button)?.apply {
            this.styleClass.add("primary-button")
            this.isDefaultButton = true
        }
        (dialog.dialogPane.lookupButton(cancelType) as? Button)?.isCancelButton = true
        dialog.setResultConverter { buttonType ->
            if (buttonType == saveType) true else null
        }
        return dialog.showAndWait().orElse(false)!!
    }

    private fun compareRules(left: JavaDependRule, right: JavaDependRule): Int {
        val lower = this.compareBound(left.lower, right.lower, true)
        if (lower != 0) {
            return lower
        }
        return this.compareBound(left.upper, right.upper, false)
    }

    private fun compareBound(left: MinecraftVersion?, right: MinecraftVersion?, nullFirst: Boolean): Int {
        if (left == null && right == null) {
            return 0
        }
        if (left == null) {
            return if (nullFirst) -1 else 1
        }
        if (right == null) {
            return if (nullFirst) 1 else -1
        }
        return left.compareTo(right)
    }

    private fun findUncoveredVersions(rules: List<JavaDependRule>): List<String> {
        val known = AppConfiguration.getCachedVersionSupport()
        if (!known.isNullOrEmpty()) {
            val uncovered = known.asSequence()
                .mapNotNull { value ->
                    try {
                        val version = MinecraftVersion(value)
                        if (version.isValid() && version.isRelease()) value to version else null
                    } catch (_: Exception) {
                        null
                    }
                }
                .filter { (_, version) -> rules.none { it.contains(version) } }
                .map { it.first }
                .distinct()
                .sortedWith { left, right -> MinecraftVersion(left).compareTo(MinecraftVersion(right)) }
                .toList()
            return if (uncovered.size > 20) {
                uncovered.take(20) + "… 共${uncovered.size}个"
            } else {
                uncovered
            }
        }
        return this.findGapDescriptions(rules)
    }

    private fun findGapDescriptions(rules: List<JavaDependRule>): List<String> {
        if (rules.isEmpty()) {
            return listOf("所有版本")
        }
        val gaps = ArrayList<String>()
        rules.first().lower?.let { gaps.add("低于$it") }
        for (index in 0 until rules.size - 1) {
            val upper = rules[index].upper ?: continue
            val nextLower = rules[index + 1].lower ?: continue
            if (upper < nextLower) {
                gaps.add("${upper}与${nextLower}之间")
            }
        }
        rules.last().upper?.let { gaps.add("高于$it") }
        return gaps
    }

    private fun maskToken(token: String, len: Int): String {
        if (token.isEmpty()) {
            return "未配置Token"
        }
        val prefixLength = minOf(len, maxOf(0, token.length - 1))
        return token.take(prefixLength) + "*".repeat(token.length - prefixLength)
    }

    private fun page(title: String, vararg cards: Node): VBox {
        val page = VBox(12.0)
        page.styleClass.add("settings-page")
        page.padding = Insets(16.0, 20.0, 16.0, 20.0)
        page.maxWidth = Double.MAX_VALUE
        val heading = Label(title)
        heading.styleClass.add("settings-heading")
        page.children.add(heading)
        cards.forEach { page.children.add(it) }
        return page
    }

    private fun card(title: String, description: String, control: Node): VBox {
        val card = VBox(6.0)
        card.styleClass.add("settings-card")
        card.maxWidth = Double.MAX_VALUE
        val titleLabel = Label(title)
        titleLabel.styleClass.add("settings-card-title")
        val descriptionLabel = Label(description)
        descriptionLabel.styleClass.add("settings-card-desc")
        descriptionLabel.isWrapText = true
        descriptionLabel.maxWidth = Double.MAX_VALUE
        card.children.addAll(titleLabel, descriptionLabel, control)
        return card
    }

    private fun chooseDirectory(field: TextField, title: String, owner: Window) {
        val chooser = DirectoryChooser().apply {
            this.title = title
            val current = File(field.text)
            if (current.isDirectory) {
                this.initialDirectory = current
            }
        }
        val selected = chooser.showDialog(owner) ?: return
        field.text = selected.absolutePath
    }

    private data class JavaDependRow(
        val expressionField: TextField,
        val javaVersionBox: ComboBox<Int>,
        val row: HBox
    )

    private data class DependRule(
        val rule: JavaDependRule,
        val javaVersion: Int
    )

    private data class JavaPathRow(
        val versionField: TextField,
        val pathField: TextField,
        val row: HBox
    )

    private data class SettingsData(
        val workingDirectory: File,
        val selectionVersions: List<String>,
        val javaPaths: Map<String, Path>,
        val javaDepends: Map<String, Int>,
        val githubUsername: String,
        val stagingDirectory: File,
        val archiveDirectory: File,
        val defaultSkipTests: Boolean,
        val stagingConflictStrategy: StagingConflictStrategy,
        val mixinAuditTarget: MixinAuditTarget,
        val autoArchiveAfterPublish: Boolean,
        val restoreBranchAfterTest: Boolean
    )
}
