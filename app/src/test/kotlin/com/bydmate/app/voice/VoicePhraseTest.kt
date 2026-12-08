package com.bydmate.app.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VoicePhraseTest {
    // Collisions are as exact as matching: another inflection is another phrase.
    @Test fun `inflections normalize apart`() {
        assertNotEquals(VoicePhrase.normalize("форточка"), VoicePhrase.normalize("форточки"))
        assertNotEquals(VoicePhrase.normalize("открой окно"), VoicePhrase.normalize("открой окна"))
    }
    @Test fun `strips punctuation and case and collapses spaces`() {
        assertEquals("поехали домой", VoicePhrase.normalize("  Поехали, домой!  "))
    }
    @Test fun `blank yields blank`() {
        assertEquals("", VoicePhrase.normalize("   "))
    }

    @Test fun `yo and fillers normalize away`() {
        assertEquals(VoicePhrase.normalize("елка"), VoicePhrase.normalize("Эй, ёлка, пожалуйста"))
    }

    @Test fun `exactness compares words without stemming`() {
        assertFalse(VoicePhrase.isExact("открой окно", "открой окна"))
        assertTrue(VoicePhrase.isExact("слушай открой окно пожалуйста", "открой окно"))
        assertTrue(VoicePhrase.isExact("Открой, ёлку!", "открой елку"))
        assertFalse(VoicePhrase.isExact("пожалуйста", "пожалуйста"))
    }

    @Test fun `a phrase inside a longer utterance is not exact`() {
        assertFalse(VoicePhrase.isExact("открой окно в машине", "окно в"))
        assertFalse(VoicePhrase.isExact("окновать", "окно"))
    }

    // --- Round A: multilingual folding ---

    @Test fun `isExact folds Turkish dotted I, apostrophes, Arabic harakat and Arabic digits`() {
        assertTrue(VoicePhrase.isExact("İPTAL ET", "iptal et"))
        assertTrue(VoicePhrase.isExact("o'n", "oʻn"))
        assertTrue(VoicePhrase.isExact("أَغْلِقِ النَّافِذَةَ", "اغلق النافذة"))
        assertTrue(VoicePhrase.isExact("٢٢", "22"))
    }

    @Test fun `normalize still drops Russian filler words`() {
        assertEquals("открой окно", VoicePhrase.normalize("Открой окно, пожалуйста"))
    }

    // --- isNear: the fuzzy budget a misheard user trigger is judged by ---

    @Test fun `isNear accepts one edit in a long word and two in a very long one`() {
        assertTrue(VoicePhrase.isNear("tryb wieczorni", "tryb wieczorny"))
        assertTrue(VoicePhrase.isNear("włącz wieczorxx", "włącz wieczorny"))
    }

    @Test fun `isNear rejects the exact phrase, other word counts and an empty phrase`() {
        assertFalse(VoicePhrase.isNear("tryb wieczorny", "tryb wieczorny"))
        assertFalse(VoicePhrase.isNear("Tryb, wieczorny!", "tryb wieczorny"))
        assertFalse(VoicePhrase.isNear("tryb wieczorni dzisiaj", "tryb wieczorny"))
        assertFalse(VoicePhrase.isNear("tryb", "tryb wieczorny"))
        assertFalse(VoicePhrase.isNear("cokolwiek", ""))
        assertFalse(VoicePhrase.isNear("", "tryb wieczorny"))
    }

    @Test fun `isNear never changes short words or numbers`() {
        assertFalse(VoicePhrase.isNear("dom wieczorny", "dum wieczorny"))
        assertFalse(VoicePhrase.isNear("scena 2", "scena 3"))
        assertFalse(VoicePhrase.isNear("okno", "okna"))
    }

    @Test fun `isNear needs five letters for one edit and eight for two`() {
        assertFalse("4 letters, 1 edit", VoicePhrase.isNear("okna", "okno"))
        assertTrue("5 letters, 1 edit", VoicePhrase.isNear("salon", "salin"))
        assertFalse("5 letters, 2 edits", VoicePhrase.isNear("salon", "sxlxn"))
        assertFalse("7 letters, 2 edits", VoicePhrase.isNear("relaksu", "rxlaksy"))
        assertTrue("8 letters, 2 edits", VoicePhrase.isNear("wieczory", "wiecxorx"))
        assertFalse("8 letters, more than 2 edits", VoicePhrase.isNear("wieczory", "wiecxrxx"))
    }

    @Test fun `isNear caps the sum over all words at two edits`() {
        assertTrue(VoicePhrase.isNear("wieczorni kołdre zimowa", "wieczorna kołdra zimowa"))
        assertFalse(VoicePhrase.isNear("wieczorni kołdre zimowi", "wieczorna kołdra zimowa"))
    }

    @Test fun `isNear allows a length difference only within the pair budget`() {
        assertTrue(VoicePhrase.isNear("tryb wieczorn", "tryb wieczorny"))
        assertFalse(VoicePhrase.isNear("tryb wieczor", "tryb wieczorny"))
    }
}
