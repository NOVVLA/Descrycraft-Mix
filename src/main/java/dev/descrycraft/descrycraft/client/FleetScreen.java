package dev.descrycraft.descrycraft.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.descrycraft.descrycraft.entity.SurfaceSurvey;
import dev.descrycraft.descrycraft.item.BatteryItem;
import dev.descrycraft.descrycraft.item.DroneModules;
import java.util.ArrayList;
import dev.descrycraft.descrycraft.network.DroneActionPayload;
import dev.descrycraft.descrycraft.network.FleetPayload;
import dev.descrycraft.descrycraft.network.ScopePayload;
import dev.descrycraft.descrycraft.network.LaunchRequest;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** The remote receives only the owner's current dimension and recorded surface observations. */
final class FleetScreen extends Screen {
    private static final int INK = 0xFFE8F4F4, CYAN = 0xFF79E7DA, MUTED = 0xFF91A9B1;
    private final net.minecraft.world.item.ItemStack[] boards = java.util.Arrays.stream(DroneModules.FLAGS)
            .mapToObj(DroneModules::moduleStack).toArray(net.minecraft.world.item.ItemStack[]::new);
    private final FleetPayload data;
    private final List<FleetPayload.Entry> fleet;
    private int selected, zoom = 5, cx, cz;
    private int dispatchId;
    private boolean dispatching;

    private FleetScreen(FleetPayload data) {
        super(label("title"));
        this.data = data;
        fleet = data.entries();
        if (!fleet.isEmpty()) select(0);
        else {
            var center = Minecraft.getInstance().player.blockPosition();
            cx = center.getX();
            cz = center.getZ();
            zoom = 1;
        }
    }

    static void open(FleetPayload data, IPayloadContext context) {
        var mc = Minecraft.getInstance();
        if (mc.player == null || DroneController.isLinked()) return;
        var next = new FleetScreen(data);
        if (mc.gui.screen() instanceof FleetScreen old && !old.fleet.isEmpty()) {
            int id = old.fleet.get(old.selected).id();
            for (int i = 0; i < next.fleet.size(); i++) {
                if (next.fleet.get(i).id() == id) next.select(i);
            }
        }
        mc.gui.setScreen(next);
    }

    private static Component label(String key, Object... args) {
        return Component.translatable("fleet.descrycraft." + key, args);
    }

    private void select(int row) {
        dispatching = false;
        selected = row;
        var entry = fleet.get(row);
        var tiles = entry.survey().tiles();
        var center = tiles.isEmpty() ? entry.pos() : tiles.getLast().pos();
        cx = center.getX();
        cz = center.getZ();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private int left() { return width / 2 - 154; }
    private int top() { return height / 2 - 114; }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float partial) {
        super.extractRenderState(g, mx, my, partial);
        int x = left(), y = top();
        g.fill(x, y, x + 308, y + 228, 0xFB0B161E);
        g.outline(x, y, 308, 228, 0xFF385A64);
        g.text(font, title, x + 9, y + 8, CYAN, false);
        if (data.stored() >= 0) {
            var pos = data.box();
            g.text(font, label("box", data.stored()), x + 9, y + 202, CYAN, false);
            g.text(font, pos.getX() + " / " + pos.getY() + " / " + pos.getZ(), x + 9, y + 214, MUTED, false);
            button(g, x + 129, y + 201, "one", data.stored() > 0);
            button(g, x + 216, y + 201, "all", data.stored() > 0);
        } else {
            g.centeredText(font, label("sight"), x + 154, y + 208, MUTED);
        }
        if (fleet.isEmpty()) {
            g.centeredText(font, label("empty"), x + 154, y + 28, MUTED);
            if (ScopeOverlay.any()) {
                g.fill(x + 16, y + 45, x + 292, y + 173, 0xFF061117);
                g.outline(x + 152, y + 107, 5, 5, INK);
                ScopeOverlay.map(g, x + 154, y + 109, 134, 60, cx, cz, zoom);
                g.centeredText(font, label("legend"), x + 154, y + 180, MUTED);
            }
            return;
        }
        for (int i = 0; i < fleet.size(); i++) {
            var row = fleet.get(i);
            int ry = y + 23 + i * 19;
            g.fill(x + 6, ry, x + 122, ry + 17, i == selected ? 0xFF23515A : 0xFF142732);
            int color = row.health() == 0 ? 0xFFFF986B : i == selected ? CYAN : INK;
            String kind = row.health() == 0 ? "wreck" : row.attack() ? "attack" : "recon";
            g.text(font, label(kind, row.id()), x + 11, ry + 5, color, false);
            if (row.leader() >= 0) {
                String badge = row.id() == row.leader() ? label("lead").getString() : "→" + row.leader();
                g.text(font, badge, x + 118 - font.width(badge), ry + 5, 0xFFFFCA65, false);
            }
        }
        var d = fleet.get(selected);
        var p = d.pos();
        g.text(font, label("status", d.health(), d.battery()), x + 131, y + 8, INK, false);
        var points = ScopeOverlay.points();
        if (points.isEmpty()) {
            dispatching = false;
            g.text(font, p.getX() + " / " + p.getY() + " / " + p.getZ(), x + 9, y + 181, MUTED, false);
        } else {
            g.fill(x + 6, y + 177, x + 122, y + 197, 0xFF453C29);
            g.centeredText(font, label(dispatching ? "back" : "orders"), x + 64, y + 183, ScopeOverlay.GOLD);
            if (mx >= x + 6 && mx < x + 122 && my >= y + 177 && my < y + 197) {
                g.setComponentTooltipForNextFrame(font, List.of(Component.literal(p.toShortString())), mx, my);
            }
        }
        int ox = x + 213, oz = y + 101;
        int count = Integer.bitCount(d.modules());
        g.fill(x + 129, y + 22, x + 297, y + 39, 0xFF193740);
        if (count == 0) {
            g.centeredText(font, label("loadout", count), ox, y + 26, CYAN);
        } else {
            int step = Math.min(17, 164 / count), bx = ox - step * count / 2;
            for (int i = 0; i < boards.length; i++) {
                int flag = DroneModules.FLAGS[i];
                if (!DroneModules.has(d.modules(), flag)) continue;
                g.pose().pushMatrix();
                g.pose().translate(bx, y + 23);
                float scale = Math.min(14, step - 1) / 16F;
                g.pose().scale(scale, scale);
                g.item(boards[i], 0, 0);
                g.pose().popMatrix();
                g.fill(bx, y + 37, bx + step - 2, y + 38, DroneModules.has(d.off(), flag) ? 0xFFFFAC60 : CYAN);
                bx += step;
            }
        }
        if (mx >= x + 129 && mx < x + 297 && my >= y + 22 && my < y + 39) {
            var lines = new ArrayList<Component>();
            lines.add(label("loadout", count));
            lines.add(Component.translatable(d.capacity() == 0 ? "screen.descrycraft.loadout.no_battery"
                    : d.capacity() == BatteryItem.COPPER_CAPACITY ? "item.descrycraft.copper_battery"
                    : "item.descrycraft.graphite_battery").append(d.capacity() == 0 ? "" : "  " + d.battery() + "%"));
            for (int flag : DroneModules.FLAGS) {
                if (!DroneModules.has(d.modules(), flag)) continue;
                var name = DroneModules.moduleStack(flag).getHoverName().copy();
                if (flag == DroneModules.JET) name.append("  " + (100 - d.jetWear() * 100 / DroneModules.JET_LIFE) + "%");
                boolean off = DroneModules.has(d.off(), flag);
                lines.add(name.append(off ? "  OFF" : "  ON").withColor(off ? MUTED : CYAN));
            }
            if (d.attack() && (DroneModules.running(d.modules(), d.off(), true) & DroneModules.PAYLOADS) == 0)
                lines.add(Component.translatable("hud.descrycraft.air"));
            g.setComponentTooltipForNextFrame(font, lines, mx, my);
        }
        g.fill(ox - 84, oz - 60, ox + 84, oz + 56, 0xFF061117);
        if (dispatching) {
            var unit = control(d);
            var mark = current(points);
            if (mark == null) {
                g.centeredText(font, label("expired"), ox, y + 78, MUTED);
            } else {
                g.fill(x + 133, y + 46, x + 293, y + 70, 0xFF453C29);
                g.centeredText(font, "<  " + mark.name() + "  >", ox, y + 54, ScopeOverlay.GOLD);
                g.centeredText(font, mark.pos().toShortString(), ox, y + 80, INK);
                g.centeredText(font, label(unit.attack() ? "attack" : "recon", unit.id()), ox, y + 99, CYAN);
                button(g, x + 129, y + 122, unit.attack() ? "impact" : "scout", ready(unit));
                button(g, x + 216, y + 122, "lure", ready(unit) && lure(unit));
                g.centeredText(font, label(lure(unit) ? "choose" : "need_lure"), ox, y + 161, MUTED);
            }
            return;
        }
        for (int i = -3; i <= 3; i++) {
            g.fill(ox + i * 16, oz - 60, ox + i * 16 + 1, oz + 56, 0xFF12292F);
            g.fill(ox - 84, oz + i * 16, ox + 84, oz + i * 16 + 1, 0xFF12292F);
        }
        if (d.attack() || d.survey().tiles().isEmpty()) {
            if (!ScopeOverlay.any()) g.centeredText(font, label(d.attack() ? "unsupported" : "waiting"), ox, oz, MUTED);
        } else {
            g.text(font, "N", ox - 3, oz - 58, CYAN, false);
            for (var tile : d.survey().tiles()) {
                int tx = ox + (tile.pos().getX() - cx) * zoom, tz = oz + (tile.pos().getZ() - cz) * zoom;
                if (tx < ox - 84 || tx + zoom > ox + 84 || tz < oz - 46 || tz + zoom > oz + 56) continue;
                g.fill(tx, tz, tx + zoom, tz + zoom, 0xFF000000 | tile.rgb());
                if (mx >= tx && mx < tx + zoom && my >= tz && my < tz + zoom) {
                    g.outline(tx, tz, zoom, zoom, INK);
                    var block = BuiltInRegistries.BLOCK.getValue(tile.block());
                    String height = tile.pos().getY() == SurfaceSurvey.UNKNOWN ? "" : " Y " + tile.pos().getY();
                    String name = block == null ? tile.block().toString() : block.getName().getString();
                    g.setComponentTooltipForNextFrame(font, List.of(Component.literal(name + "  X " + tile.pos().getX()
                            + " Z " + tile.pos().getZ() + height)), mx, my);
                }
            }
        }
        ScopeOverlay.map(g, ox, oz, 80, 52, cx, cz, zoom);
        if (DroneModules.has(d.modules(), DroneModules.GAUSSIAN)) {
            g.fill(x + 129, y + 159, x + 210, y + 175, 0xFF243E46);
            g.centeredText(font, label("scan_settings"), x + 169, y + 163, CYAN);
            if (d.leader() >= 0) g.centeredText(font, label("spacing" + d.spacing()), x + 261, y + 163, CYAN);
        } else if (d.leader() >= 0) {
            g.fill(x + 129, y + 159, x + 297, y + 175, 0xFF243E46);
            g.centeredText(font, label("spacing" + d.spacing()), ox, y + 163, CYAN);
        } else {
            g.centeredText(font, label("pan"), ox, y + 162, MUTED);
        }
        d = control(d);
        button(g, x + 129, y + 177, d.reachable() ? "link" : "offline", d.reachable());
        button(g, x + 216, y + 177, d.leader() >= 0 ? "recall_group" : "recall", d.health() > 0);
    }

    private ScopePayload.Waypoint current(List<ScopePayload.Waypoint> points) {
        for (var point : points) if (point.id() == dispatchId) return point;
        return null;
    }

    private boolean ready(FleetPayload.Entry unit) {
        return unit.reachable() && unit.battery() > 0 && unit.health() > 0;
    }

    private boolean lure(FleetPayload.Entry unit) {
        return DroneModules.has(unit.modules() & ~unit.off(), DroneModules.LURE);
    }

    private FleetPayload.Entry control(FleetPayload.Entry selected) {
        for (var entry : fleet) if (entry.id() == selected.leader()) return entry;
        return selected;
    }

    private void button(GuiGraphicsExtractor g, int x, int y, String key, boolean enabled) {
        g.fill(x, y, x + 81, y + 20, enabled ? 0xFF20505A : 0xFF1C2930);
        g.centeredText(font, label(key), x + 40, y + 6, enabled ? CYAN : MUTED);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() != InputConstants.MOUSE_BUTTON_LEFT) return false;
        double x = event.x() - left(), y = event.y() - top();
        if (data.stored() > 0 && y >= 201 && y < 221 && (x >= 129 && x < 210 || x >= 216 && x < 297)) {
            ClientPacketDistributor.sendToServer(new LaunchRequest(data.box(), x >= 216));
            return true;
        }
        if (fleet.isEmpty()) {
            if (x >= 16 && x < 292 && y >= 45 && y < 173) {
                cx += (int) Math.floor((x - 154) / zoom);
                cz += (int) Math.floor((y - 109) / zoom);
            }
            return true;
        }
        var points = ScopeOverlay.points();
        if (x >= 6 && x < 122 && y >= 177 && y < 197 && !points.isEmpty()) {
            dispatching = !dispatching;
            if (dispatching) dispatchId = points.getLast().id();
            return true;
        }
        if (x >= 6 && x < 122 && y >= 23 && y < 23 + fleet.size() * 19) {
            select((int) (y - 23) / 19);
        } else if (dispatching) {
            var mark = current(points);
            if (mark == null) return true;
            if (x >= 133 && x < 293 && y >= 46 && y < 70) {
                int index = Math.floorMod(points.indexOf(mark) + (x < 213 ? -1 : 1), points.size());
                dispatchId = points.get(index).id();
            } else if (y >= 122 && y < 142) {
                var unit = control(fleet.get(selected));
                if (!ready(unit)) return true;
                int action;
                if (x >= 129 && x < 210) action = unit.attack()
                        ? DroneActionPayload.ACTION_IMPACT : DroneActionPayload.ACTION_SCOUT;
                else if (x >= 216 && x < 297 && lure(unit)) action = DroneActionPayload.ACTION_LURE;
                else return true;
                ClientPacketDistributor.sendToServer(new DroneActionPayload(action, unit.id(), mark.id()));
                onClose();
            }
        } else if (x >= 129 && x < 297 && y >= 41 && y < 158) {
            cx += (int) Math.floor((x - 213) / zoom);
            cz += (int) Math.floor((y - 101) / zoom);
        } else if (x >= 129 && x < 210 && y >= 159 && y < 175
                && DroneModules.has(fleet.get(selected).modules(), DroneModules.GAUSSIAN)) {
            Minecraft.getInstance().gui.setScreen(new ScanSettingsScreen(this, fleet.get(selected)));
        } else if (x >= 129 && x < 297 && y >= 159 && y < 175 && fleet.get(selected).leader() >= 0) {
            ClientPacketDistributor.sendToServer(new DroneActionPayload(DroneActionPayload.ACTION_SPACING,
                    fleet.get(selected).leader()));
        } else if (y >= 177 && y < 197) {
            var d = control(fleet.get(selected));
            int action;
            if (x >= 129 && x < 210 && d.reachable()) action = DroneActionPayload.ACTION_ENTER;
            else if (x >= 216 && x < 297 && d.health() > 0) action = DroneActionPayload.ACTION_RECALL;
            else return false;
            ClientPacketDistributor.sendToServer(new DroneActionPayload(action, d.id()));
            onClose();
        }
        return true;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        zoom = Math.clamp(zoom + (int) Math.signum(vertical), 1, 12);
        return true;
    }
}
