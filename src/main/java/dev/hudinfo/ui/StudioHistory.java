package dev.hudinfo.ui;

import com.google.gson.JsonObject;
import java.util.ArrayDeque;

/** Bounded, draft-local history. A pointer gesture is recorded as one edit. */
final class StudioHistory {
    private static final int LIMIT = 32;
    private final ArrayDeque<JsonObject> undo = new ArrayDeque<>();
    private final ArrayDeque<JsonObject> redo = new ArrayDeque<>();
    private boolean gesture;
    private boolean recordedGesture;

    record Snapshot(java.util.List<JsonObject> undo,java.util.List<JsonObject> redo){}
    Snapshot snapshot(){return new Snapshot(undo.stream().map(JsonObject::deepCopy).toList(),redo.stream().map(JsonObject::deepCopy).toList());}
    void restore(Snapshot value){undo.clear();redo.clear();value.undo().forEach(x->undo.addLast(x.deepCopy()));value.redo().forEach(x->redo.addLast(x.deepCopy()));endGesture();}
    void clear() { undo.clear(); redo.clear(); endGesture(); }
    boolean canUndo() { return !undo.isEmpty(); }
    boolean canRedo() { return !redo.isEmpty(); }
    void beginGesture() { gesture = true; recordedGesture = false; }
    void endGesture() { gesture = false; recordedGesture = false; }

    void record(JsonObject previous) {
        if (gesture && recordedGesture) return;
        recordedGesture = gesture;
        push(undo, previous);
        redo.clear();
    }

    JsonObject undo(JsonObject current) { return move(undo, redo, current); }
    JsonObject redo(JsonObject current) { return move(redo, undo, current); }

    private static JsonObject move(ArrayDeque<JsonObject> from, ArrayDeque<JsonObject> to, JsonObject current) {
        if (from.isEmpty()) return null;
        push(to, current);
        return from.removeLast();
    }

    private static void push(ArrayDeque<JsonObject> stack, JsonObject state) {
        if (stack.size() == LIMIT) stack.removeFirst();
        stack.addLast(state.deepCopy());
    }
}
