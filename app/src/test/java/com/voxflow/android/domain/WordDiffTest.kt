package com.voxflow.android.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WordDiffTest {

    @Test
    fun equalSentencesProduceOnlyEqualTokens() {
        val tokens = WordDiff.diff("hello world today", "hello world today")
        assertEquals(3, tokens.size)
        assertTrue(tokens.all { it.op == DiffOp.EQUAL })
    }

    @Test
    fun fillerRemovalShowsDeletions() {
        val tokens = WordDiff.diff("um hello uh world", "hello world")
        val deleted = tokens.filter { it.op == DiffOp.DELETE }.map { it.text }
        val equal = tokens.filter { it.op == DiffOp.EQUAL }.map { it.text }
        assertEquals(listOf("um", "uh"), deleted)
        assertEquals(listOf("hello", "world"), equal)
    }

    @Test
    fun selfCorrectionShowsDeleteAndInsert() {
        val tokens = WordDiff.diff("meet Tuesday actually no Thursday", "meet Thursday")
        assertEquals("meet", tokens.first().text)
        assertEquals(DiffOp.EQUAL, tokens.first().op)
        assertEquals("Thursday", tokens.last().text)
        assertEquals(DiffOp.EQUAL, tokens.last().op)
        assertTrue(tokens.any { it.op == DiffOp.DELETE && it.text == "Tuesday" })
    }

    @Test
    fun handlesEmptyInputs() {
        assertTrue(WordDiff.diff("", "").isEmpty())
        val inserted = WordDiff.diff("", "added text")
        assertTrue(inserted.all { it.op == DiffOp.INSERT })
        val deleted = WordDiff.diff("old text", "")
        assertTrue(deleted.all { it.op == DiffOp.DELETE })
    }
}
