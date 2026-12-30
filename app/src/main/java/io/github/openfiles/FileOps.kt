package io.github.openfiles

import java.io.File

fun list(dir: File, hidden: Boolean): List<File>? = dir.listFiles()
    ?.filter { hidden || !it.isHidden }
    ?.sortedWith(compareBy<File> { !it.isDirectory }.thenBy { it.name.lowercase() })

fun child(dir: File, name: String): File {
    require(name.isNotBlank() && '/' !in name && name != "." && name != "..") { "Invalid name" }
    return File(dir, name).also { require(!it.exists()) { "$name already exists" } }
}

/** Copies or moves without overwriting. The source is deleted only after a full copy. */
fun transfer(source: File, dir: File, move: Boolean) {
    require(source.exists()) { "Source no longer exists" }
    val target = child(dir, source.name)
    require(!target.canonicalPath.startsWith(source.canonicalPath + File.separator)) {
        "Can't put a folder inside itself"
    }
    if (move && source.renameTo(target)) return
    try {
        source.copyRecursively(target)
    } catch (e: Exception) {
        target.deleteRecursively()
        throw e
    }
    if (move) check(source.deleteRecursively()) { "Copied, but couldn't remove all of the original" }
}

const val LIMIT = 500

/** Every file and folder below dir, skipping Android's private app folders. */
fun walk(dir: File, hidden: Boolean): Sequence<File> = dir.walkTopDown()
    .onEnter { it == dir || ((hidden || !it.isHidden) && !(it.name == "data" && it.parentFile?.name == "Android")) }
    .filter { it != dir && (hidden || !it.isHidden) }
