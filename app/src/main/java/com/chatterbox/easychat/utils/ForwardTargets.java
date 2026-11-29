package com.chatterbox.easychat.utils;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Small ordered selection set with the Stage 3 forward cap. */
public final class ForwardTargets {

    public static final int MAX_TARGETS = 5;

    private final Map<String, Boolean> ids = new LinkedHashMap<>();

    /** Returns false when the selection is already full. */
    public boolean add(String id) {
        if (id == null || ids.containsKey(id)) {
            return true;
        }
        if (ids.size() >= MAX_TARGETS) {
            return false;
        }
        ids.put(id, Boolean.TRUE);
        return true;
    }

    public void remove(String id) {
        ids.remove(id);
    }

    public List<String> ids() {
        return new ArrayList<>(ids.keySet());
    }

    public int size() {
        return ids.size();
    }
}
