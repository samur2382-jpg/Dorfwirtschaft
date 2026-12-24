package de.dorfwirtschaft.client;

import de.dorfwirtschaft.Net;
import de.dorfwirtschaft.View;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.List;

/** Kassenbuch im Holzrahmen: Reiter (Steuertruhe) oder Briefliste (Briefkasten). */
public class LedgerScreen extends Screen {
    private static final int W = 316, H = 228;
    private static final int INK = 0xFF3B2A18, FADED = 0xFF7A6342, RED = 0xFF9C2B1E;
    private static final int LIST_ROWS = 8;

    private View view;
    private int page, scroll, listOffset, contentHeight;
    private boolean opened;

    public LedgerScreen(View view) {
        super(Text.literal(view.title));
        this.view = view;
    }

    boolean shows(View other) {
        return other.pos == view.pos && other.mailbox == view.mailbox;
    }

    void update(View next) {
        view = next;
        page = Math.min(page, view.pages.size() - 1);
        clearAndInit();
    }

    private int left() { return (width - W) / 2; }
    private int top() { return (height - H) / 2; }
    private int textLeft() { return left() + (view.mailbox ? 82 : 14); }
    private int textTop() { return top() + 44; }
    private int textBottom() { return top() + H - (view.actions.isEmpty() ? 12 : 52); }

    @Override
    protected void init() {
        if (view.mailbox) {
            for (int row = 0; row < LIST_ROWS && listOffset + row < view.pages.size(); row++) {
                int index = listOffset + row;
                View.Page p = view.pages.get(index);
                addDrawableChild(ButtonWidget.builder(Text.literal((p.unread ? "✉ " : "") + p.title), b -> select(index))
                        .dimensions(left() + 10, top() + 30 + row * 20, 64, 18).build());
            }
            addDrawableChild(ButtonWidget.builder(Text.literal("▲"), b -> moveList(-LIST_ROWS))
                    .dimensions(left() + 10, top() + H - 34, 30, 18).build());
            addDrawableChild(ButtonWidget.builder(Text.literal("▼"), b -> moveList(LIST_ROWS))
                    .dimensions(left() + 44, top() + H - 34, 30, 18).build());
            if (!opened) {
                opened = true;
                markRead(0);
            }
        } else {
            int tab = (W - 20) / view.pages.size();
            for (int i = 0; i < view.pages.size(); i++) {
                int index = i;
                ButtonWidget button = ButtonWidget.builder(Text.literal(view.pages.get(i).title), b -> select(index))
                        .dimensions(left() + 10 + i * tab, top() + 22, tab - 2, 18).build();
                button.active = i != page;
                addDrawableChild(button);
            }
        }
        // Aktionsleiste: höchstens vier Knöpfe je Zeile.
        for (int i = 0; i < view.actions.size(); i++) {
            View.Action action = view.actions.get(i);
            addDrawableChild(ButtonWidget.builder(Text.literal(action.label), b -> press(action.id))
                    .dimensions(left() + 10 + (i % 4) * 75, top() + H - 46 + (i / 4) * 20, 71, 18).build());
        }
    }

    private void press(String action) {
        ClientPlayNetworking.send(new Net.Press(view.pos + ";" + action));
    }

    private void select(int index) {
        page = index;
        scroll = 0;
        if (view.mailbox) markRead(index);
        clearAndInit();
    }

    private void markRead(int index) {
        View.Page p = view.pages.get(index);
        if (p.unread && p.title.startsWith("Tag ")) {
            p.unread = false;
            press("read:" + p.title.substring(4));
        }
    }

    private void moveList(int by) {
        int next = listOffset + by;
        if (next >= 0 && next < view.pages.size()) {
            listOffset = next;
            clearAndInit();
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        int max = Math.max(0, contentHeight - (textBottom() - textTop()));
        scroll = Math.max(0, Math.min(max, scroll - (int) (vertical * 14)));
        return true;
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        int x = left(), y = top();
        context.fill(x - 2, y - 2, x + W + 2, y + H + 2, 0xFF1E1208);
        context.fill(x, y, x + W, y + H, 0xFF7A5330);
        context.fill(x + 5, y + 5, x + W - 5, y + H - 5, 0xFFE9D9B0);
        context.fill(x + 7, y + 7, x + W - 7, y + H - 7, 0xFFF3E7C4);
        for (int cx : new int[]{x + 1, x + W - 5}) {
            for (int cy : new int[]{y + 1, y + H - 5}) context.fill(cx, cy, cx + 4, cy + 4, 0xFFD9B44A);
        }
        context.drawText(textRenderer, view.title, x + (W - textRenderer.getWidth(view.title)) / 2, y + 11, INK, false);
        if (view.mailbox) context.fill(x + 78, y + 26, x + 79, y + H - 12, FADED);

        context.enableScissor(textLeft(), textTop(), x + W - 10, textBottom());
        int lineY = textTop() + 2 - scroll;
        for (String line : view.pages.get(page).lines) {
            lineY += draw(context, line.split("\\|", -1), textLeft(), lineY, x + W - 14 - textLeft());
        }
        contentHeight = lineY + scroll - textTop();
        context.disableScissor();
        super.render(context, mouseX, mouseY, delta);
    }

    /** Zeichnet eine Zeile und liefert ihre Höhe. */
    private int draw(DrawContext c, String[] f, int x, int y, int w) {
        switch (f[0]) {
            case "h" -> {
                c.drawText(textRenderer, f[1], x, y + 3, RED, false);
                c.fill(x, y + 13, x + w, y + 14, FADED);
                return 18;
            }
            case "kv" -> {
                pair(c, f[1], f[2], x, y, w);
                return 11;
            }
            case "item" -> {
                Identifier id = Identifier.of(f[1]);
                c.drawItem(new ItemStack(Registries.ITEM.get(id)), x, y);
                pair(c, f[2], f[3], x + 20, y + 4, w - 20);
                return 18;
            }
            case "bar" -> {
                pair(c, f[1], f[2], x, y, w);
                c.fill(x, y + 11, x + w, y + 17, 0xFFCDBA8C);
                c.fill(x, y + 11, x + (int) (w * Double.parseDouble(f[3])), y + 17, Integer.parseInt(f[4]));
                return 24;
            }
            case "spark" -> {
                c.drawText(textRenderer, f[1], x, y, INK, false);
                c.fill(x, y + 11, x + w, y + 41, 0xFFE3D2A4);
                if (!f[2].isEmpty()) {
                    String[] values = f[2].split(",");
                    long max = 1;
                    for (String s : values) max = Math.max(max, Long.parseLong(s));
                    int bar = Math.max(1, w / 60);
                    for (int i = 0; i < values.length; i++) {
                        int h = (int) (Long.parseLong(values[i]) * 28 / max);
                        c.fill(x + i * bar, y + 40 - h, x + i * bar + Math.max(1, bar - 1), y + 40, 0xFF2E9E57);
                    }
                }
                return 47;
            }
            default -> {
                int height = 0;
                for (String part : wrap(f.length > 1 ? f[1] : "", w)) {
                    c.drawText(textRenderer, part, x, y + height, INK, false);
                    height += 10;
                }
                return height + 1;
            }
        }
    }

    private void pair(DrawContext c, String key, String value, int x, int y, int w) {
        int valueWidth = textRenderer.getWidth(value);
        String shortKey = key;
        while (shortKey.length() > 1 && textRenderer.getWidth(shortKey) > w - valueWidth - 6) {
            shortKey = shortKey.substring(0, shortKey.length() - 1);
        }
        c.drawText(textRenderer, shortKey, x, y, INK, false);
        c.drawText(textRenderer, value, x + w - valueWidth, y, FADED, false);
    }

    private List<String> wrap(String text, int w) {
        List<String> out = new ArrayList<>();
        String line = "";
        for (String word : text.split(" ")) {
            String next = line.isEmpty() ? word : line + " " + word;
            if (!line.isEmpty() && textRenderer.getWidth(next) > w) {
                out.add(line);
                line = word;
            } else {
                line = next;
            }
        }
        out.add(line);
        return out;
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
