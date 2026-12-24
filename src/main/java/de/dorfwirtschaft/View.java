package de.dorfwirtschaft;

import java.util.ArrayList;
import java.util.List;

/** Fertig aufbereitete Bildschirmdaten, als JSON an den Client geschickt. */
public class View {
    public static class Page {
        public String title = "";
        public boolean unread;
        public List<String> lines = new ArrayList<>();

        public Page() {}
        public Page(String title) { this.title = title; }
    }

    public static class Action {
        public String id = "";
        public String label = "";

        public Action() {}
        public Action(String id, String label) {
            this.id = id;
            this.label = label;
        }
    }

    public boolean mailbox;
    public long pos;
    public String title = "";
    public List<Page> pages = new ArrayList<>();
    public List<Action> actions = new ArrayList<>();
}
