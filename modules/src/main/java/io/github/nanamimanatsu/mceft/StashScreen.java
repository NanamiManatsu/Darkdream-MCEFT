package io.github.nanamimanatsu.mceft;

import com.mojang.blaze3d.systems.RenderSystem;
import io.github.nanamimanatsu.mceft.domain.Placement;
import io.github.nanamimanatsu.mceft.storage.StashService;
import io.github.nanamimanatsu.mceft.storage.StashService.Entry;
import io.github.nanamimanatsu.mceft.storage.StashService.View;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.*;

import static io.github.nanamimanatsu.mceft.StashLayout.*;

/** Server snapshots supply the stash and equipped containers. */
final class StashScreen extends Screen {
    private static final int WHITE = 0xffe1e7e8, DIM = 0xff92a5ad, EDGE = 0xff3c464a;
    private static final int GOLD = 0xffecce6a, BLUE = 0xff8fd3ea;
    private static final ResourceLocation FRAME = ResourceLocation.parse("mceft:textures/gui/frame.png");
    private static final String[] TABS = {"总览","装备","健康","自定义","技能","地图","任务","成就","转生"};
    private static final String[] SYMBOLS = {"♟","◆","✚","◉","✦","⌖","▤","★","◇"};
    private static final String[] FILTERS = {"▦","◇","◈","✚","◐","⚡","◆","▣","▥","☰","✦","◉","⌖","✧","✓"};
    private static final String[] HOTKEYS = {"G","Mb5","1","2","3","4","5","6","7","8","9","0"};
    private static final String[] FOOT = {"角色","商人","市场","预设","手册","消息","调查","扩展"};
    private final Map<String, Entry> equipped = new HashMap<>();
    private ContainerPanel panel = ContainerPanel.measure(0, 0, 0);
    private StashLayout layout;
    private int scroll, equipmentScroll;
    private UUID selected;
    private Click firstClick;
    private boolean contents;
    private int closeX, closeY;
    private View last;
    private List<Entry> items = List.of();
    private boolean customFrame;

    StashScreen() { super(Component.literal("物资整备")); }

    @Override protected void init() {
        layout = StashLayout.fit(width, height);
        customFrame = minecraft.getResourceManager().getResource(FRAME).isPresent();
        equipmentScroll = Math.min(equipmentScroll, maxEquipmentScroll());
        if (last != null) scroll = Math.min(scroll, maxScroll());
    }

    @Override public boolean isPauseScreen() { return false; }

    @Override public void onClose() {
        if (selected != null) selected = null;
        else super.onClose();
    }

    @Override public void removed() {
        StashIcons.clear();
        if (Mceft.INBOX.showing() && Mceft.INBOX.view() != null && minecraft.getConnection() != null
                && minecraft.getConnection().getConnection().isConnected()) {
            PacketDistributor.sendToServer(Mceft.INBOX.begin("leave"));
        }
        Mceft.INBOX.clear();
    }

    private void sync(View view) {
        if (view == last) return;
        firstClick = null;
        last = view;
        items = view.items().stream().filter(i -> i.container() == null && i.slot() == null && i.grid().name().equals("main"))
                .sorted(Comparator.comparingInt((Entry i) -> i.grid().y()).thenComparingInt(i -> i.grid().x())).toList();
        equipped.clear();
        for (var i : view.items()) if (i.slot() != null) equipped.put(i.slot(), i);
        panel = ContainerPanel.measure(gridHeight("rig"), gridHeight("bag"), gridHeight("secure"));
        equipmentScroll = Math.min(equipmentScroll, maxEquipmentScroll());
        if (view.items().stream().noneMatch(i -> i.id().equals(selected))) selected = null;
        scroll = Math.min(scroll, maxScroll());
    }

    private Entry at(int x, int y) {
        if (x >= 656 && x < 784 && y >= 50 && y < layout.bottom()) {
            int rowY = y + equipmentScroll - 20;
            if (rowY >= panel.rig() && rowY < panel.rig()+128) return equipped.get("rig");
            if (rowY >= panel.bag() && rowY < panel.bag()+128) return equipped.get("bag");
            if (rowY >= panel.secure() && rowY < panel.secure()+128) return equipped.get("secure");
        }
        if (!layout.inside(x, y)) return null;
        int col = (x - X) / CELL, row = (y - Y + scroll) / CELL;
        for (var i : items) {
            var size = i.template().footprint(i.grid().rotation());
            int dx = col - i.grid().x(), dy = row - i.grid().y();
            if (dx >= 0 && dx < size.width() && dy >= 0 && dy < size.height()) return i;
        }
        return null;
    }

    @Override public boolean mouseClicked(double mx, double my, int button) {
        int x = layout.x(mx), y = layout.y(my);
        if (button != 0 && button != 1) return false;
        if (selected != null) {
            int actionY = layout.height()/2+86;
            if (!contents && button == 0 && x >= 876 && x < 1044 && y >= actionY && y < actionY+34) {
                last.items().stream().filter(i -> i.id().equals(selected)).findFirst().ifPresent(this::toggle);
                return true;
            }
            if (button == 0 && x >= closeX && x < closeX+32 && y >= closeY && y < closeY+26) onClose();
            return true;
        }
        if (button == 0 && x >= 1740 && x < 1908 && y >= 0 && y < 44) {
            onClose();
            return true;
        }
        var hit = at(x, y);
        Click previous = firstClick;
        firstClick = null;
        if (hit == null) return false;
        contents = button == 0 && !hit.template().layout().grids().isEmpty();
        if (contents) {
            var click = new Click(hit.id(), net.minecraft.Util.getMillis());
            if (!click.follows(previous)) {
                firstClick = click;
                return true;
            }
        }
        selected = hit.id();
        return true;
    }

    private void toggle(Entry i) {
        if (Mceft.INBOX.waiting() || StashService.equipmentSlot(i.template()) == null) return;
        PacketDistributor.sendToServer(Mceft.INBOX.begin((i.slot() == null ? "equip " : "unequip ") + i.id()));
        selected = null;
    }

    private int maxScroll() { return Math.max(0, last.layout().grids().get("main").height()*CELL - layout.gridHeight()); }
    private int maxEquipmentScroll() { return Math.max(0, panel.bottom() - layout.bottom()); }

    @Override public boolean mouseScrolled(double mx, double my, double horizontal, double vertical) {
        if (last == null || selected != null) return false;
        firstClick = null;
        int x = layout.x(mx), y = layout.y(my), delta = (int)Math.round(vertical * CELL);
        if (x >= 620 && x <= 1225 && y >= 48 && y < layout.bottom()) {
            equipmentScroll = Math.clamp(equipmentScroll - delta, 0, maxEquipmentScroll());
        } else if (layout.inside(x,y)) scroll = Math.clamp(scroll - delta, 0, maxScroll());
        else return false;
        return true;
    }

    private void text(GuiGraphics g, String label, int x, int y, float size, int color) {
        var p = g.pose();
        p.pushPose();
        p.translate(x, y, 0);
        p.scale(size, size, 1);
        g.drawString(font, label, 0, 0, color, false);
        p.popPose();
    }

    private void right(GuiGraphics g, String label, int x, int y, float size, int color) {
        text(g, label, x - Math.round(font.width(label) * size), y, size, color);
    }

    private String name(Entry i) {
        return switch (i.template().key()) {
            case "mceft:field_rig" -> "分袋胸挂";
            case "mceft:safe_case" -> "便携安全箱";
            case "mceft:canvas_pack" -> "帆布背包";
            case "mceft:cell" -> "便携电池";
            case "mceft:ceramic_bead" -> "陶珠";
            case "mceft:flask" -> "野外水壶";
            default -> Component.translatableWithFallback("item." + i.template().key().replace(':','.'),
                    i.template().key()).getString();
        };
    }

    private static String amount(Entry i) {
        if (i.template().capacity() > 0) return i.remaining() + "/" + i.template().capacity();
        if (i.charge() >= 0) return i.charge() + "%";
        if (i.quantity() > 1) return Integer.toString(i.quantity());
        return "";
    }

    private void frame(GuiGraphics g, int x, int y, int w, int h) {
        if (!customFrame) {
            g.renderOutline(x, y, w, h, EDGE);
            return;
        }
        int[] xx = {x, x+8, x+w-8, x+w}, yy = {y, y+8, y+h-8, y+h};
        RenderSystem.enableBlend();
        for (int a = 0; a < 3; a++) for (int b = 0; b < 3; b++) {
            g.blit(FRAME, xx[a], yy[b], xx[a+1]-xx[a], yy[b+1]-yy[b], a*8f, b*8f, 8, 8, 24, 24);
        }
        RenderSystem.disableBlend();
    }

    @Override public void render(GuiGraphics g, int mx, int my, float partial) {
        var view = Mceft.INBOX.view();
        if (view == null) { super.onClose(); return; }
        sync(view);
        for (var i : view.items()) StashIcons.prepare(g, i.template());
        int x = layout.x(mx), y = layout.y(my);
        g.fillGradient(0,0,width,height,0xff203444,0xff03070c);
        var p = g.pose();
        p.pushPose();
        p.translate(layout.left(), layout.top(), 0);
        p.scale(layout.scale(), layout.scale(), 1);
        int bottom = layout.bottom();
        g.fillGradient(0,0,WIDTH,layout.height(),0xff1d3242,0xff06090b);
        g.fillGradient(0,48,WIDTH,bottom,0xff0b1821,0xff040608);
        g.fillGradient(12,49,616,bottom,0x551d2232,0xaa000104);
        g.fillGradient(621,49,1216,bottom,0x6026444a,0x70030607);
        g.fill(617,49,621,bottom,0xff111e26);
        frame(g,11,48,1897,bottom-48);
        equipment(g);
        containers(g);
        var hover = selected == null ? at(x,y) : null;
        stash(g,hover);
        chrome(g, x >= 1740 && y < 44);
        if (Mceft.INBOX.status().equals("rejected") || Mceft.INBOX.status().equals("stale")) {
            text(g,"操作未完成，请检查槽位或仓库空间",650,55,1.7f,0xffffbd85);
        }
        if (selected != null) {
            view.items().stream().filter(i -> i.id().equals(selected)).findFirst().ifPresent(i -> {
                if (contents) containerWindow(g,i);
                else detail(g,i);
            });
        } else if (hover != null) {
            String label = name(hover);
            int w = Math.min(450, font.width(label)*2+22), tx = Math.min(WIDTH-w-8,x+16);
            g.fill(tx,y+16,tx+w,y+48,0xf9000000);
            g.renderOutline(tx,y+16,w,32,EDGE);
            text(g,font.plainSubstrByWidth(label,(w-20)/2),tx+10,y+24,2,WHITE);
        }
        p.popPose();
    }

    private void chrome(GuiGraphics g, boolean back) {
        int h = layout.height();
        for (int j = TABS.length-1; j >= 0; j--) {
            int x = 12+j*122;
            boolean active = j==1;
            for (int k = 0; k < 30; k++) {
                int color = active ? 0xfff4f7fa-k*0x020202 : 0xff2a3a47-(k/2)*0x010101;
                g.fill(x,12+k,x+116+k,13+k,color);
            }
            int ink = active ? 0xff14202e : WHITE;
            text(g,SYMBOLS[j],x+20,19,1.9f, ink);
            text(g,TABS[j],x+46,19,1.9f,ink);
        }
        text(g,"返回",1768,11,2.8f,back ? GOLD : WHITE);
        int row = h - 121;
        header(g,558,row-25,128,"快捷栏",false);
        for (int j=0; j<HOTKEYS.length; j++) {
            int x = 558+j*70;
            g.fillGradient(x,row,x+65,row+65,0xff0b0e10,0xff212327);
            g.renderOutline(x,row,65,65,0xff53595b);
            g.fill(x+2,row+2,x+(j==1?36:22),row+22,0xffc3cbca);
            text(g,HOTKEYS[j],x+5,row+6,1.5f,0xff1c2326);
        }
        text(g,"NIGHTMARE    /    MCEFT   ·   装备预览",12,h-54,1.65f,DIM);
        g.fill(0,h-33,WIDTH,h,0xff030405);
        text(g,"☰   主菜单",18,h-25,1.85f,DIM);
        text(g,"◆   整备区",136,h-25,1.85f,DIM);
        for (int j=0;j<FOOT.length;j++) {
            int x = 1092+j*96;
            g.fill(x,h-30,x+90,h-2,j==0?0xffbab7a0:0xff16191c);
            text(g,SYMBOLS[j]+"  "+FOOT[j],x+10,h-24,1.7f,j==0?0xff101518:DIM);
        }
        text(g,"⚙",1880,h-27,2.3f,DIM);
    }

    private void header(GuiGraphics g, int x, int y, int w, String label, boolean arrow) {
        g.fillGradient(x,y,x+w,y+18,0xff384145,0xff111518);
        text(g,label,x+4,y+1,1.94f,WHITE);
        if (arrow) right(g,">",x+w-5,y+2,1.6f,DIM);
    }

    private void slot(GuiGraphics g, int x, int y, int w, int h, String label, String ghost) {
        header(g,x,y,w,label,true);
        y += 20;
        g.fill(x,y,x+w,y+h,0x97030508);
        for (int u=0;u<w;u+=10) {
            int v=Math.min(w-u,h);
            stripe(g,x+u,y,v);
        }
        for (int v=10;v<h;v+=10) stripe(g,x,y+v,Math.min(h-v,w));
        g.renderOutline(x,y,w,h,0xff33393c);
        if (ghost == null) return;
        if (ghost.equals("headset") || ghost.equals("glasses")) {
            int sx=x+w/2, sy=y+h/2;
            int c=0xff374248;
            if (ghost.equals("headset")) {
                g.fill(sx-27,sy-37,sx+27,sy-31,c);
                for (int side : new int[]{-1,1}) {
                    g.fill(sx+side*27,sy-32,sx+side*33,sy+20,c);
                    g.fill(sx+side*19,sy,sx+side*37,sy+30,c);
                }
                g.fill(sx-24,sy+32,sx,sy+35,c);
            } else {
                g.fill(sx-43,sy-9,sx+43,sy-5,c);
                g.renderOutline(sx-40,sy-7,34,24,c);
                g.renderOutline(sx+6,sy-7,34,24,c);
            }
            return;
        }
        RenderSystem.enableBlend();
        RenderSystem.setShaderColor(.68f,.75f,.77f,.34f);
        int size = Math.min(w,h)-12;
        g.blit(ResourceLocation.withDefaultNamespace("textures/item/"+ghost+".png"),
                x+(w-size)/2,y+6,size,size,0f,0f,16,16,16,16);
        RenderSystem.setShaderColor(1,1,1,1);
        RenderSystem.disableBlend();
    }

    private void stripe(GuiGraphics g, int x, int y, int length) {
        g.pose().pushPose();
        g.pose().translate(x,y,0);
        g.pose().mulPose(com.mojang.math.Axis.ZP.rotationDegrees(45));
        g.fill(2,-2,(int)(length*1.414)-2,2,0x0d9cb2c4);
        g.pose().popPose();
    }

    private void equipment(GuiGraphics g) {
        g.fill(22,69,103,109,0xff27303a);
        text(g,"◆",55,79,2.3f,WHITE);
        g.renderOutline(122,69,381,40,0xff55636b);
        text(g,"PRESET   01",238,80,2.15f,WHITE);
        g.fill(524,69,605,109,0xff233037);
        text(g,"▣",556,79,2.3f,DIM);
        // Neutral silhouette, independent of the primary server's skin and equipment.
        int body = 0xff25292e;
        g.fill(253,182,362,295,body);
        g.fill(222,300,393,582,body);
        g.fill(157,306,217,583,body);
        g.fill(398,306,458,583,body);
        g.fill(222,588,304,834,body);
        g.fill(311,588,393,834,body);
        slot(g,65,147,128,128,"耳机","headset");
        slot(g,249,147,128,128,"头部装备","iron_helmet");
        slot(g,433,147,128,128,"面部装备","leather_helmet");
        slot(g,65,313,128,46,"臂带","string");
        slot(g,65,393,128,48,"身份牌","name_tag");
        slot(g,249,313,128,128,"身体护甲","iron_chestplate");
        slot(g,433,313,128,128,"眼部装备","glasses");
        slot(g,65,481,312,127,"主武器 (吊索)",null);
        slot(g,433,481,128,127,"枪套",null);
        slot(g,65,652,312,127,"主武器 (背部)",null);
        slot(g,433,652,128,127,"刀鞘",null);
        int y = layout.bottom()-53;
        text(g,"负重   -- kg",34,y,1.9f,0xffa5cfb1);
        text(g,"✚  --",193,y,2.4f,0xffbcdd54);
        text(g,"水分  --",321,y,2,BLUE);
        text(g,"能量  --",467,y,2,0xffded5ac);
    }

    private void clip(GuiGraphics g, int x, int y, int w, int h) {
        g.enableScissor(layout.screenX(x),layout.screenY(y),layout.screenX(x+w),layout.screenY(y+h));
    }

    private void cells(GuiGraphics g,int x,int y,int cols,int rows) {
        g.fill(x,y,x+cols*CELL,y+rows*CELL,0xff303638);
        for (int a=0;a<cols;a++) for (int b=0;b<rows;b++) {
            int u=x+a*CELL, v=y+b*CELL;
            g.fillGradient(u+1,v+1,u+CELL,v+CELL,0xff191d20,0xff111416);
        }
        g.renderOutline(x,y,cols*CELL,rows*CELL,0xff51595c);
    }

    private void bar(GuiGraphics g,int x,int y,int h,int value,int max) {
        int len = h*h/(h+max), pos = y + (h-len)*value/Math.max(max,1);
        g.fill(x,y,x+6,y+h,0xff11181b);
        g.fill(x,pos,x+6,pos+len,0xffa4b6bd);
    }

    private void containers(GuiGraphics g) {
        clip(g,623,50,590,layout.bottom()-50);
        g.pose().pushPose();
        g.pose().translate(0,-equipmentScroll,0);
        equipmentRow(g,"rig",panel.rig(),"战术胸挂","leather_chestplate");
        int pockets = panel.pockets(), y = pockets + 20;
        header(g,656,pockets,128,"口袋",false);
        for (int j=0;j<4;j++) cells(g,656+j*70,y,1,j==1||j==2?2:1);
        header(g,946,pockets,128,"特殊装备栏",false);
        for (int j=0;j<3;j++) {
            int x = 946+j*73;
            g.fill(x,y,x+65,y+65,0xff101417);
            text(g,"SPEC",x+11,y+27,1.8f,0xff50595c);
        }
        equipmentRow(g,"bag",panel.bag(),"背包","bundle");
        equipmentRow(g,"secure",panel.secure(),"安全箱","chest_minecart");
        g.pose().popPose();
        g.disableScissor();
        if (maxEquipmentScroll() > 0) bar(g,1217,51,layout.bottom()-53,equipmentScroll,maxEquipmentScroll());
    }

    private void stash(GuiGraphics g, Entry hover) {
        text(g,"▦",1231,57,2,GOLD);
        g.fill(1265,57,1384,76,0xff263239);
        text(g,"搜索",1272,60,1.5f,DIM);
        g.fill(1390,57,1509,76,0xff263239);
        text(g,"▦  整理栏位",1397,60,1.5f,DIM);
        int rows = last.layout().grids().get("main").height();
        int used = items.stream().mapToInt(i -> i.template().size().width()*i.template().size().height()).sum();
        right(g,"仓库    "+used+" / "+(rows*COLUMNS)+" 格",1893,56,1.85f,WHITE);
        for (int j=0;j<FILTERS.length;j++) {
            int y=79+j*34;
            g.fill(1229,y,1261,y+31,j==0?0xff6e858a:0xff232d33);
            text(g,FILTERS[j],1236,y+7,1.95f,WHITE);
        }
        clip(g,X,Y,CELL*COLUMNS,layout.gridHeight());
        int start = scroll / CELL;
        int visible = Math.min(rows-start,layout.gridHeight()/CELL+2);
        cells(g,X,Y-scroll%CELL,COLUMNS,visible);
        for (var i : items) {
            int y = Y-scroll+i.grid().y()*CELL;
            if (y < layout.bottom() && y + i.template().footprint(i.grid().rotation()).height()*CELL > Y) {
                drawAt(g,i,X,Y-scroll,i==hover || firstClick != null && firstClick.id().equals(i.id()));
            }
        }
        if (rows*CELL < layout.gridHeight()) {
            int end=Y+rows*CELL;
            g.fill(X,end,X+CELL*COLUMNS,layout.bottom(),0xff0a0e11);
            text(g,"仓库末端   /   "+rows+" 行",X+12,end+14,1.5f,DIM);
        }
        g.disableScissor();
        bar(g,1899,Y,layout.gridHeight(),scroll,maxScroll());
    }

    private void drawAt(GuiGraphics g, Entry i, int x, int y, boolean hover) {
        var s = i.template().footprint(i.grid().rotation());
        drawItem(g,i,x+i.grid().x()*CELL,y+i.grid().y()*CELL,s.width()*CELL,s.height()*CELL,hover);
    }

    private void drawItem(GuiGraphics g, Entry i, int x, int y, int w, int h, boolean hover) {
        int color = switch (i.template().key()) {
            case "mceft:field_rig", "mceft:safe_case", "mceft:canvas_pack" -> 0xff352940;
            case "mceft:flask" -> 0xff27434d;
            case "mceft:cell" -> 0xff4e482d;
            default -> 0xff353a3e;
        };
        g.fillGradient(x,y,x+w,y+h,color,0xff191e22);
        int side = Math.min(w,h)-4;
        if (i.template().key().equals("mceft:flask") || i.template().key().equals("mceft:cell")) {
            side = Math.min(Math.max(w,h)-6, Math.min(w,h)*4/3);
        }
        g.pose().pushPose();
        g.pose().translate(x+w/2,y+h/2,0);
        if (i.grid()!=null && i.grid().rotation()==Placement.Rotation.QUARTER_TURN) {
            g.pose().mulPose(com.mojang.math.Axis.ZP.rotationDegrees(90));
        }
        StashIcons.draw(g,i.template(),-side/2,-side/2,side);
        g.pose().popPose();
        g.renderOutline(x,y,w,h,hover?GOLD:0xff59636a);
        if (w>80 || h>80) right(g,font.plainSubstrByWidth(name(i),(int)((w-6)/1.45)),x+w-4,y+3,1.45f,WHITE);
        String amount = amount(i);
        if (!amount.isEmpty()) {
            g.fill(x+w-8-Math.round(font.width(amount)*1.55f),y+h-16,x+w-1,y+h-1,0xcc000000);
            right(g,amount,x+w-4,y+h-14,1.55f,i.template().capacity()>0?0xffff8757:GOLD);
        }
    }

    private record GridPreview(Entry item) {
        int width() {
            return item.template().layout().grids().values().stream().mapToInt(s -> s.width()*CELL+7).sum()-7;
        }
        int height() {
            return item.template().layout().grids().values().stream().mapToInt(s -> s.height()*CELL).max().orElseThrow();
        }
        float scale() { return Math.min(1f, 414f/width()); }
    }

    private int gridHeight(String key) {
        if (!equipped.containsKey(key)) return 0;
        var grid = new GridPreview(equipped.get(key));
        return Math.round(grid.height()*grid.scale());
    }

    private void equipmentRow(GuiGraphics g, String key, int y, String label, String ghost) {
        var item = equipped.get(key);
        if (item == null) {
            slot(g,656,y,128,128,label,ghost);
            return;
        }
        header(g,656,y,128,label,true);
        drawItem(g,item,656,y+20,128,128,firstClick != null && firstClick.id().equals(item.id()));
        var grid = new GridPreview(item);
        g.pose().pushPose();
        g.pose().translate(791,y+20,0);
        g.pose().scale(grid.scale(),grid.scale(),1);
        drawContents(g,grid);
        g.pose().popPose();
    }

    private void drawContents(GuiGraphics g, GridPreview grid) {
        var bag = grid.item();
        var grids = bag.template().layout().grids();
        var keys = grids.keySet().stream().sorted(Comparator
                .comparing((String k) -> !k.equals("main")).thenComparing(k -> k)).toList();
        int offset = 0;
        for (String key : keys) {
            var area = grids.get(key);
            cells(g,offset,0,area.width(),area.height());
            for (var child : last.items()) {
                if (bag.id().equals(child.container()) && child.grid().name().equals(key)) {
                    drawAt(g,child,offset,0,false);
                }
            }
            offset += area.width()*CELL+7;
        }
    }

    private void containerWindow(GuiGraphics g, Entry bag) {
        var grid = new GridPreview(bag);
        int width = grid.width(), height = grid.height();
        float scale = Math.min(1f, Math.min((WIDTH-64f)/width, (layout.height()-96f)/height));
        int w = Math.max(220, Math.round(width*scale)+12), h = Math.round(height*scale)+38;
        int x = (WIDTH-w)/2, y = (layout.height()-h)/2;
        closeX = x+w-34;
        closeY = y+2;
        g.fill(x,y,x+w,y+h,0xff050607);
        g.fill(x+2,y+2,x+w-2,y+27,0xff24292c);
        g.renderOutline(x,y,w,h,GOLD);
        text(g,font.plainSubstrByWidth(name(bag),(w-52)/2),x+9,y+5,1.8f,WHITE);
        g.fill(closeX,closeY,closeX+30,closeY+23,0xff641c18);
        text(g,"×",closeX+9,closeY+4,1.8f,WHITE);
        g.pose().pushPose();
        g.pose().translate((WIDTH-width*scale)/2,y+32,0);
        g.pose().scale(scale,scale,1);
        drawContents(g,grid);
        g.pose().popPose();
    }

    private void detail(GuiGraphics g, Entry i) {
        closeX = 1326;
        closeY = layout.height()/2-258;
        int y = layout.height()/2-258;
        g.fill(560,y,1360,y+516,0xff050607);
        g.fill(562,y+2,1358,y+24,0xff24292c);
        frame(g,560,y,800,516);
        text(g,font.plainSubstrByWidth(name(i),375),572,y+5,1.8f,WHITE);
        g.fill(1328,y+3,1356,y+22,0xff641c18);
        text(g,"×",1336,y+5,1.8f,WHITE);
        var t = i.template();
        right(g,String.format(Locale.ROOT,"%.3f kg",t.weightGrams()*(double)i.quantity()/1000),1342,y+35,1.8f,WHITE);
        StashIcons.draw(g,t,818,y+38,284);
        g.fill(562,y+340,1358,y+383,0xff1c2022);
        if (StashService.equipmentSlot(t) != null) {
            g.fill(876,y+344,1044,y+378,0xff285463);
            text(g,i.slot()==null ? "装备" : "卸下回仓",924,y+352,2f,WHITE);
        }
        text(g,"物品检视",582,y+354,1.8f,WHITE);
        right(g,"ESC   返回",1338,y+354,1.7f,DIM);
        row(g,580,y+400,"占用尺寸",t.size().width()+" × "+t.size().height());
        row(g,967,y+400,"物品数量",Integer.toString(i.quantity()));
        if (t.capacity()>0) row(g,580,y+434,"资源量",i.remaining()+" / "+t.capacity());
        else if (i.charge()>=0) row(g,580,y+434,"电量",i.charge()+"%");
        else if (!t.layout().isEmpty()) {
            long cells = t.layout().grids().values().stream().mapToLong(s -> (long)s.width()*s.height()).sum();
            row(g,580,y+434,"内部容量",cells+" 格");
        } else row(g,580,y+434,"堆叠上限",Integer.toString(t.maxStack()));
        if (t.maxDurability()>0) row(g,967,y+434,"耐久度",i.durability()+" / "+t.maxDurability());
    }

    private void row(GuiGraphics g,int x,int y,String label,String value) {
        g.fill(x,y,x+373,y+26,0xff131619);
        text(g,label,x+8,y+6,1.6f,DIM);
        right(g,value,x+364,y+6,1.6f,WHITE);
    }
}
