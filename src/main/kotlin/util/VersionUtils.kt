package util

import version.VersionBranchName
import java.nio.file.Path
import kotlin.math.max

fun listVersionBranches(path: Path): List<String> {
    val branches = listBranch(path)
    val list = ArrayList<String>(branches.size)
    for (branch in branches) {
        if (!VersionBranchName.isValid(branch)) {
            continue
        }
        list.add(branch)
    }
    return list.sortedWith { left, right -> versionCompare(left, right) }
}

fun versionCompare(s1: String, s2: String): Int {
    val arr1 = s1.split(".")
    val arr2 = s2.split(".")
    val max = max(arr1.size, arr2.size)
    for (index in 0 until max) {
        val i1 = if (index >= arr1.size) 0 else arr1[index].toInt()
        val i2 = if (index >= arr2.size) 0 else arr2[index].toInt()
        val n = i1.compareTo(i2)
        if (n != 0) {
            return -n
        }
    }
    return 0
}
