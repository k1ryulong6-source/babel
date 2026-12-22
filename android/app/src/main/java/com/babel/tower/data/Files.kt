package com.babel.tower.data

import java.io.File

/** Writes the whole file or leaves the old one: the text goes to a neighbour first, which then takes its place. */
internal fun File.replace(text: String) {
    val part = File(parentFile, "$name.part")
    part.outputStream().use { it.write(text.toByteArray()); it.fd.sync() }
    check(part.renameTo(this)) { "could not write $name" }
}

/** A list kept in [file]. One that can't be read is put aside rather than overwritten by the next save. */
internal fun <T> readOrSetAside(file: File, read: () -> List<T>): List<T> {
    if (!file.exists()) return emptyList()
    return runCatching(read).getOrElse { file.renameTo(File(file.parentFile, "${file.name}.bad")); emptyList() }
}
