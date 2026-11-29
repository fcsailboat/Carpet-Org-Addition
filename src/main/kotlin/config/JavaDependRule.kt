package config

import version.MinecraftVersion

data class JavaDependRule(
    val expression: String,
    val lower: MinecraftVersion?,
    val upper: MinecraftVersion?
) {
    fun contains(version: MinecraftVersion): Boolean {
        if (this.lower != null && version < this.lower) {
            return false
        }
        if (this.upper != null && version > this.upper) {
            return false
        }
        return true
    }

    fun overlaps(other: JavaDependRule): Boolean {
        if (this.upper != null && other.lower != null && this.upper < other.lower) {
            return false
        }
        if (other.upper != null && this.lower != null && other.upper < this.lower) {
            return false
        }
        return true
    }

    companion object {
        fun parse(expression: String): JavaDependRule {
            val text = expression.trim()
            if (text.isEmpty()) {
                throw IllegalArgumentException("版本表达式不能为空")
            }
            val exact = parseVersion(text)
            if (exact != null) {
                return JavaDependRule(text, exact, exact)
            }
            val split = text.split("-").map { it.trim() }.filter { it.isNotEmpty() }
            if (split.size == 1 && text.endsWith("+")) {
                val lower = parseVersion(split[0].removeSuffix("+").trim())
                    ?: throw IllegalArgumentException("无法解析版本表达式：$text")
                return JavaDependRule(text, lower, null)
            }
            if (split.size == 1 && text.endsWith("-")) {
                val upper = parseVersion(split[0])
                    ?: throw IllegalArgumentException("无法解析版本表达式：$text")
                return JavaDependRule(text, null, upper)
            }
            if (split.size == 2) {
                val lower = parseVersion(split[0])
                    ?: throw IllegalArgumentException("无法解析版本表达式：$text")
                val upper = parseVersion(split[1])
                    ?: throw IllegalArgumentException("无法解析版本表达式：$text")
                if (lower > upper) {
                    throw IllegalArgumentException("版本范围起点大于终点：$text")
                }
                return JavaDependRule(text, lower, upper)
            }
            throw IllegalArgumentException("无法解析版本表达式：$text")
        }

        private fun parseVersion(value: String): MinecraftVersion? {
            return try {
                MinecraftVersion(value).takeIf { it.isValid() }
            } catch (_: Exception) {
                null
            }
        }
    }
}
