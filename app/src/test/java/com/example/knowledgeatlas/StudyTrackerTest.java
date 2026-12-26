package com.example.knowledgeatlas;

import com.example.knowledgeatlas.models.Topic;
import com.example.knowledgeatlas.utils.StudyTracker;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class StudyTrackerTest {

    private static Topic topic(int id, Integer parentId, int progress, boolean completed) {
        Topic t = new Topic("Topic " + id, "", "", "", 1, parentId, "u1");
        t.id = id;
        t.progress = progress;
        t.isCompleted = completed;
        return t;
    }

    @Test
    public void computeBranchRollup_averagesWholeSubtree() {
        Topic root = topic(1, null, 0, false);
        Topic child1 = topic(2, 1, 100, true);
        Topic child2 = topic(3, 1, 50, false);
        Topic grandchild = topic(4, 3, 50, false);
        List<Topic> all = Arrays.asList(root, child1, child2, grandchild);

        StudyTracker.BranchRollup rollup = StudyTracker.computeBranchRollup(all, root);

        assertEquals(3, rollup.descendantCount);
        assertEquals(50, rollup.averageProgress);
        assertFalse(rollup.allCompleted);
    }

    @Test
    public void computeBranchRollup_handlesPreexistingCyclesSafely() {
        Topic a = topic(1, 2, 100, true);
        Topic b = topic(2, 1, 0, false);

        StudyTracker.BranchRollup rollup = StudyTracker.computeBranchRollup(Arrays.asList(a, b), a);

        assertEquals(1, rollup.descendantCount);
        assertEquals(50, rollup.averageProgress);
        assertFalse(rollup.allCompleted);
    }

    @Test
    public void countCompletedBranches_requiresDescendantsAndAllComplete() {
        Topic lonelyRoot = topic(1, null, 100, true);
        Topic doneRoot = topic(2, null, 100, true);
        Topic doneChild = topic(3, 2, 100, true);
        Topic partialRoot = topic(4, null, 100, true);
        Topic partialChild = topic(5, 4, 40, false);

        int completed = StudyTracker.countCompletedBranches(
                Arrays.asList(lonelyRoot, doneRoot, doneChild, partialRoot, partialChild)
        );

        assertEquals(1, completed);
        assertTrue(StudyTracker.computeBranchRollup(Arrays.asList(doneRoot, doneChild), doneRoot).allCompleted);
    }

    @Test
    public void findContinueLearningTopic_prioritizesLastVisitedThenInProgress() {
        Topic t1 = topic(1, null, 0, false);
        Topic t2 = topic(2, 1, 60, false);
        Topic t3 = topic(3, 1, 20, false);
        Topic done = topic(4, 1, 100, true);
        List<Topic> all = Arrays.asList(t1, t2, t3, done);

        Topic pickedVisited = StudyTracker.findContinueLearningTopic(all, 3);
        assertNotNull(pickedVisited);
        assertEquals(3, pickedVisited.id);

        Topic pickedAfterDone = StudyTracker.findContinueLearningTopic(all, 4);
        assertNotNull(pickedAfterDone);
        assertEquals(2, pickedAfterDone.id);

        assertNull(StudyTracker.findContinueLearningTopic(Collections.singletonList(done), 4));
    }
}
