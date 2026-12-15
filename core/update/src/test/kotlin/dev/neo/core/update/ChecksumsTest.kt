package dev.neo.core.update

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ChecksumsTest {

    @get:Rule
    val temp = TemporaryFolder()

    private fun fileWith(text: String): File = temp.newFile().apply { writeText(text) }

    @Test
    fun `sha-256 of a known text`() {
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            sha256Hex(fileWith("abc"))
        )
    }

    @Test
    fun `sha-256 of an empty file`() {
        assertEquals(
            "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
            sha256Hex(fileWith(""))
        )
    }
}
