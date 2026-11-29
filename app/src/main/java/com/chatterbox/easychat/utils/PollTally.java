package com.chatterbox.easychat.utils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Pure helpers for group poll tallies. No Android or Firestore types. */
public final class PollTally {

    public static final int MAX_OPTIONS = 6;

    private PollTally() {
    }

    /** Firestore stores vote lists as lists of numbers; keep only valid indexes. */
    public static Map<String, List<Integer>> parseVotes(Object raw) {
        Map<String, List<Integer>> votes = new HashMap<>();
        if (!(raw instanceof Map)) {
            return votes;
        }
        for (Map.Entry<?, ?> entry : ((Map<?, ?>) raw).entrySet()) {
            if (!(entry.getKey() instanceof String) || !(entry.getValue() instanceof List)) {
                continue;
            }
            List<Integer> indexes = new ArrayList<>();
            for (Object value : (List<?>) entry.getValue()) {
                if (value instanceof Number) {
                    int index = ((Number) value).intValue();
                    if (index >= 0 && index < MAX_OPTIONS) {
                        indexes.add(index);
                    }
                }
            }
            if (!indexes.isEmpty()) {
                votes.put((String) entry.getKey(), indexes);
            }
        }
        return votes;
    }

    /** One increment per selected option; multi-choice voters count in every chosen bar. */
    public static int[] counts(Map<String, List<Integer>> votes, int optionCount) {
        int[] counts = new int[Math.max(0, Math.min(optionCount, MAX_OPTIONS))];
        if (votes == null) {
            return counts;
        }
        for (List<Integer> vote : votes.values()) {
            if (vote == null) {
                continue;
            }
            for (int index : vote) {
                if (index >= 0 && index < counts.length) {
                    counts[index]++;
                }
            }
        }
        return counts;
    }

    /** Each voter contributes once, regardless of how many options they picked. */
    public static int voterCount(Map<String, List<Integer>> votes) {
        if (votes == null) {
            return 0;
        }
        int count = 0;
        for (List<Integer> vote : votes.values()) {
            if (vote != null && !vote.isEmpty()) {
                count++;
            }
        }
        return count;
    }

    public static int percent(int count, int voters) {
        return voters <= 0 ? 0 : (int) Math.round(count * 100.0 / voters);
    }

    /** Tapping the selected single option clears the vote; another option replaces it. */
    public static List<Integer> toggleSingle(List<Integer> current, int option) {
        if (current != null && current.size() == 1 && current.get(0) == option) {
            return new ArrayList<>();
        }
        return new ArrayList<>(Collections.singletonList(option));
    }

    /** Tapping a selected multi-choice option removes it; otherwise adds it in order. */
    public static List<Integer> toggleMulti(List<Integer> current, int option, int optionCount) {
        List<Integer> result = current == null ? new ArrayList<>() : new ArrayList<>(current);
        if (result.contains(option)) {
            result.remove(Integer.valueOf(option));
        } else if (option >= 0 && option < optionCount) {
            result.add(option);
            Collections.sort(result);
        }
        return result;
    }
}
