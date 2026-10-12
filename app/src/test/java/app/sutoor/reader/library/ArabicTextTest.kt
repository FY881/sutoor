package app.sutoor.reader.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArabicTextTest {
    @Test fun normalizesHamzaYaTaMarbutaTashkeelDigits() {
        assertEquals("الي مدرسه ابن رشد 12", ArabicText.normalize("إلى مَدْرَسَةُ أبنُ رُشْد ١٢"))
        assertEquals("مسوول", ArabicText.normalize("مسؤول"))
        assertEquals("كتاب", ArabicText.normalize("کتاب"))
        assertEquals("abc", ArabicText.normalize("  ABC  "))
    }

    @Test fun sortKeyDropsArticle() {
        assertEquals("ايام", ArabicText.sortKey("الأيام"))
        assertEquals("حرب والسلم", ArabicText.sortKey("الحرب والسلم"))
        assertEquals("old man", ArabicText.sortKey("The Old Man"))
        assertEquals("ال", ArabicText.sortKey("ال")) // too short to strip
    }

    @Test fun arabicAlphabeticalOrderIgnoringAl() {
        val titles = listOf("ياسمين", "الأيام", "بداية", "Zebra", "الثلاثية", "أولاد حارتنا", "apple")
        ArabicText.arabicFirst = false
        assertEquals(listOf("apple", "Zebra", "أولاد حارتنا"), titles.sortedWith(ArabicText.comparator).take(3))
        ArabicText.arabicFirst = true
        assertEquals(listOf("أولاد حارتنا", "الأيام", "بداية", "الثلاثية", "ياسمين", "apple", "Zebra"), titles.sortedWith(ArabicText.comparator))
        ArabicText.arabicFirst = false // JVM default locale is not Arabic: restore for the other tests
    }

    @Test fun numbersByValueAndBlanksLast() {
        assertEquals(listOf("2 cats", "10 dogs", "\uFFFF"), listOf("\uFFFF", "10 dogs", "2 cats").sortedWith(ArabicText.comparator))
    }

    @Test fun searchIsHamzaAndArticleInsensitive() {
        assertTrue(ArabicText.matches("ايام", "الأيّام"))
        assertTrue(ArabicText.matches("مقدمة ابن خلدون", "مُقَدِّمَةُ إبن خلدون"))
        assertTrue(ArabicText.matches("القاهرة", "ثلاثية القاهره"))
        assertTrue(ArabicText.matches("tolstoy", "War and Peace", "Leo Tolstoy"))
        assertFalse(ArabicText.matches("دمشق", "ثلاثية القاهرة"))
    }
}
