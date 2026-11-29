package com.chatterbox.easychat.utils;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Pure JVM tests for poll counting and vote toggling. */
public class PollTallyTest {

    private static Map<String, List<Integer>> votes() {
        Map<String, List<Integer>> votes = new HashMap<>();
        votes.put("a", Arrays.asList(0));
        votes.put("b", Arrays.asList(1, 2));
        votes.put("c", Arrays.asList(2));
        return votes;
    }

    @Test
    public void countsOneIncrementPerSelectedOption() {
        assertArrayEquals(new int[] {1, 1, 2}, PollTally.counts(votes(), 3));
    }

    @Test
    public void voterCountIsIndependentOfMultiChoice() {
        assertEquals(3, PollTally.voterCount(votes()));
        assertEquals(0, PollTally.voterCount(null));
        Map<String, List<Integer>> empty = new HashMap<>();
        empty.put("a", new ArrayList<Integer>());
        assertEquals(0, PollTally.voterCount(empty));
    }

    @Test
    public void percentagesUseVoterCountAsDenominatorAndRound() {
        assertEquals(33, PollTally.percent(1, 3));
        assertEquals(67, PollTally.percent(2, 3));
        assertEquals(100, PollTally.percent(4, 4));
        assertEquals(0, PollTally.percent(3, 0));
    }

    @Test
    public void parseVotesDropsInvalidValues() {
        Map<String, Object> raw = new HashMap<>();
        raw.put("a", Arrays.asList(0L, 9L));
        raw.put("b", Arrays.asList("1"));
        raw.put("c", new ArrayList<Integer>());
        raw.put("d", 1);
        Map<String, List<Integer>> parsed = PollTally.parseVotes(raw);
        assertEquals(Arrays.asList(0), parsed.get("a"));
        assertFalse(parsed.containsKey("b"));
        assertFalse(parsed.containsKey("c"));
        assertFalse(parsed.containsKey("d"));
        assertTrue(PollTally.parseVotes(null).isEmpty());
    }

    @Test
    public void toggleSingleReplacesOrClears() {
        assertEquals(Arrays.asList(1), PollTally.toggleSingle(Arrays.asList(0), 1));
        assertTrue(PollTally.toggleSingle(Arrays.asList(1), 1).isEmpty());
        assertEquals(Arrays.asList(0), PollTally.toggleSingle(null, 0));
    }

    @Test
    public void toggleMultiAddsRemovesAndIgnoresOutOfRange() {
        assertEquals(Arrays.asList(0, 2), PollTally.toggleMulti(Arrays.asList(2), 0, 3));
        assertEquals(Arrays.asList(2), PollTally.toggleMulti(Arrays.asList(0, 2), 0, 3));
        assertEquals(Arrays.asList(1), PollTally.toggleMulti(null, 1, 3));
        assertTrue(PollTally.toggleMulti(null, 3, 3).isEmpty());
    }
}
