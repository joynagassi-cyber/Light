package com.example.ui.screens

import com.example.data.model.StudyTask
import com.example.data.model.wouldCreateTaskCycle
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TaskDependenciesTest {
    @Test fun detectsDirectAndTransitiveCyclesWithoutLoopingOnExistingBadData() {
        val graph = listOf(
            StudyTask(id = "draft"), StudyTask(id = "design", predecessorIds = listOf("draft")),
            StudyTask(id = "review", predecessorIds = listOf("design")),
            StudyTask(id = "x", predecessorIds = listOf("y")), StudyTask(id = "y", predecessorIds = listOf("x", "missing")),
        ).associateBy { it.id }
        assertTrue(wouldCreateTaskCycle("draft", "draft", graph))
        assertTrue(wouldCreateTaskCycle("draft", "design", graph))
        assertTrue(wouldCreateTaskCycle("draft", "review", graph))
        assertFalse(wouldCreateTaskCycle("draft", "x", graph))
        assertFalse(wouldCreateTaskCycle("review", "draft", graph))
    }
}
