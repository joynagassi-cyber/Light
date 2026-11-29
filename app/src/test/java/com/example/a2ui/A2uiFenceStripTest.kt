package com.example.a2ui

import com.example.data.repository.stripA2uiFences
import org.junit.Assert.assertEquals
import org.junit.Test

class A2uiFenceStripTest {

    @Test fun `texte sans bloc a2ui est conserve`() {
        assertEquals("Bonjour le monde", stripA2uiFences("Bonjour le monde"))
    }

    @Test fun `un bloc a2ui est retire proprement`() {
        val input = "Voici le plan.\n```a2ui\n{\"version\":\"v0.9\"}\n```\nBonne journée"
        assertEquals("Voici le plan.\n\nBonne journée", stripA2uiFences(input))
    }

    @Test fun `bloc non termine retire jusqu a la fin`() {
        val input = "Texte avant ```a2ui\n{\"partiel\":\"jamais fermé\""
        assertEquals("Texte avant", stripA2uiFences(input))
    }

    @Test fun `plusieurs blocs et casse ignoree`() {
        val input = "a ```A2UI\n{}\n``` b ```a2Ui\n{}\n``` c"
        assertEquals("a\nb\nc", stripA2uiFences(input))
    }

    @Test fun `texte uniquement constitue d un bloc a2ui devient vide`() {
        assertEquals("", stripA2uiFences("```a2ui\n{\"version\":\"v0.9\"}\n```"))
    }

    @Test fun `espaces autour du fence sont normalises`() {
        val input = "début   ```a2ui\n{}\n```   fin"
        assertEquals("début\nfin", stripA2uiFences(input))
    }
}
