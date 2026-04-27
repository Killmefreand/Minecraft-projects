package com.example.examplemod;

import noppes.npcs.shared.client.gui.components.GuiBasic;
import noppes.npcs.shared.client.gui.components.GuiButtonNop;
import noppes.npcs.shared.client.gui.components.GuiLabel;
import noppes.npcs.shared.client.gui.listeners.IGuiInterface;

public class LandbridgeConfirmDeleteSubGui extends GuiBasic {
    public static final int YES_ID = 0;
    public static final int NO_ID = 1;

    public final int requestId;
    public final String targetName;
    public boolean confirmed;

    public LandbridgeConfirmDeleteSubGui(int requestId, String targetName) {
        this.requestId = requestId;
        this.targetName = targetName;
        this.imageWidth = 240;
        this.imageHeight = 90;
        this.drawDefaultBackground = true;
        this.closeOnEsc = true;
    }

    @Override
    public void m_7856_() {
        super.m_7856_();
        GuiLabel title = new GuiLabel(0, "Delete folder?", guiLeft + 12, guiTop + 14);
        title.setColor(0xFFFFFF);
        addLabel(title);

        GuiLabel target = new GuiLabel(1, targetName, guiLeft + 12, guiTop + 32);
        target.setColor(0xFFFFFF);
        addLabel(target);

        addButton(new GuiButtonNop((IGuiInterface) this, YES_ID, guiLeft + 36, guiTop + 58, 70, 20, "Yes"));
        addButton(new GuiButtonNop((IGuiInterface) this, NO_ID, guiLeft + 132, guiTop + 58, 70, 20, "No"));
    }

    @Override
    public void buttonEvent(GuiButtonNop button) {
        confirmed = button.id == YES_ID;
        close();
    }
}
