package com.example.examplemod.mixin;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.slf4j.Logger;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.example.examplemod.CustomNpcSubcategoryStore;
import com.mojang.logging.LogUtils;

import net.minecraft.client.gui.screens.Screen;
import noppes.npcs.client.gui.select.GuiDialogSelection;
import noppes.npcs.controllers.data.Dialog;
import noppes.npcs.controllers.data.DialogCategory;
import noppes.npcs.shared.client.gui.components.GuiBasic;
import noppes.npcs.shared.client.gui.components.GuiCustomScrollNop;
import noppes.npcs.shared.client.gui.listeners.ICustomScrollListener;

@Mixin(value = GuiDialogSelection.class, remap = false)
public abstract class GuiDialogSelectionMixin extends GuiBasic implements ICustomScrollListener {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int SUB_SCROLL_ID = 9450;
    private static final int SUB_LABEL_ID = 9451;
    private static final String NO_DIALOG_SELECTION = "__landbridge_no_dialog_selection__";

    @Shadow private HashMap<String, DialogCategory> categoryData;
    @Shadow private HashMap<String, Dialog> dialogData;
    @Shadow private GuiCustomScrollNop scrollCategories;
    @Shadow private GuiCustomScrollNop scrollDialogs;
    @Shadow private DialogCategory selectedCategory;
    @Shadow public Dialog selectedDialog;

    private GuiCustomScrollNop landbridgeSubcategories;
    private String landbridgeSelectedSubcategory = CustomNpcSubcategoryStore.GENERAL;

    @Inject(method = "m_7856_", at = @At("TAIL"))
    private void landbridge$initSubcategories(CallbackInfo ci) {
        LOGGER.debug("[Landbridge Subcategories][Dialog Pick] init selectedCategory={} categoryCount={} dialogCount={}",
                selectedCategory != null ? selectedCategory.title + "#" + selectedCategory.id : "<none>",
                categoryData != null ? categoryData.size() : -1,
                dialogData != null ? dialogData.size() : -1);
        landbridge$layoutColumns();
        landbridge$refreshSubcategories();
        landbridge$filterDialogs();
    }

    @Inject(method = "scrollClicked", at = @At("HEAD"), cancellable = true)
    private void landbridge$folderScrollClicked(double mouseX, double mouseY, int mouseButton, GuiCustomScrollNop scroll, CallbackInfo ci) {
        if (scroll == landbridgeSubcategories || scroll.id == SUB_SCROLL_ID) {
            GuiCustomScrollNop folderScroll = scroll.id == SUB_SCROLL_ID ? scroll : landbridgeSubcategories;
            String selected = folderScroll.getSelected();
            if (selected != null && !selected.isBlank()) {
                landbridgeSelectedSubcategory = selected;
            }
            landbridge$clearDialogSelectionOnly();
            LOGGER.debug("[Landbridge Subcategories][Dialog Pick] folder clicked selected={} rawSelected={} scrollId={}",
                    landbridgeSelectedSubcategory,
                    selected,
                    scroll.id);
            landbridge$filterDialogs();
            landbridge$refreshSubcategories();
            ci.cancel();
        }
    }

    @Inject(method = "scrollClicked", at = @At("TAIL"))
    private void landbridge$afterScrollClicked(double mouseX, double mouseY, int mouseButton, GuiCustomScrollNop scroll, CallbackInfo ci) {
        if (scroll == scrollCategories) {
            LOGGER.debug("[Landbridge Subcategories][Dialog Pick] category clicked selectedCategory={}",
                    selectedCategory != null ? selectedCategory.title + "#" + selectedCategory.id : "<none>");
            selectedDialog = null;
            landbridgeSelectedSubcategory = CustomNpcSubcategoryStore.GENERAL;
            landbridge$refreshSubcategories();
            landbridge$filterDialogs();
            landbridge$clearDialogSelectionOnly();
        }
    }

    private void landbridge$layoutColumns() {
        if (scrollCategories == null || scrollDialogs == null) {
            LOGGER.debug("[Landbridge Subcategories][Dialog Pick] layout skipped categoryScroll={} dialogScroll={}",
                    scrollCategories != null, scrollDialogs != null);
            return;
        }

        int left = scrollCategories.guiLeft;
        int top = scrollCategories.guiTop;
        int right = scrollDialogs.guiLeft + scrollDialogs.getWidth();
        int height = scrollCategories.getHeight();
        int gap = 3;
        int columnWidth = Math.max(96, (right - left - gap * 2) / 3);

        scrollCategories.guiLeft = left;
        scrollCategories.guiTop = top;
        scrollCategories.setSize(columnWidth, height);

        landbridgeSubcategories = new GuiCustomScrollNop((Screen) (Object) this, SUB_SCROLL_ID);
        landbridgeSubcategories.listener = (ICustomScrollListener) (Object) this;
        landbridgeSubcategories.guiLeft = left + columnWidth + gap;
        landbridgeSubcategories.guiTop = top;
        landbridgeSubcategories.setSize(columnWidth, height);
        landbridgeSubcategories.visible = true;
        addScroll(landbridgeSubcategories);

        scrollDialogs.guiLeft = left + (columnWidth + gap) * 2;
        scrollDialogs.guiTop = top;
        scrollDialogs.setSize(columnWidth, height);

        if (getLabel(SUB_LABEL_ID) == null) {
            addLabel(new noppes.npcs.shared.client.gui.components.GuiLabel(
                    SUB_LABEL_ID,
                    "Folders",
                    landbridgeSubcategories.guiLeft + 4,
                    guiTop + 4));
        } else {
            getLabel(SUB_LABEL_ID).setX(landbridgeSubcategories.guiLeft + 4);
            getLabel(SUB_LABEL_ID).setY(guiTop + 4);
        }

        if (getLabel(1) != null) {
            getLabel(1).setX(scrollDialogs.guiLeft + 4);
            getLabel(1).setY(guiTop + 4);
        }

        LOGGER.debug("[Landbridge Subcategories][Dialog Pick] layout left={} top={} right={} width={} height={} folderRegistered={} visible={}",
                left, top, right, columnWidth, height, getScroll(SUB_SCROLL_ID) != null, landbridgeSubcategories.visible);
    }

    private void landbridge$refreshSubcategories() {
        if (landbridgeSubcategories == null) {
            LOGGER.debug("[Landbridge Subcategories][Dialog Pick] refresh skipped; folder scroll is null");
            return;
        }

        if (selectedCategory == null) {
            LOGGER.debug("[Landbridge Subcategories][Dialog Pick] refresh cleared; no selected category");
            landbridgeSubcategories.clear();
            return;
        }

        List<String> folders = CustomNpcSubcategoryStore.getSubcategories("dialog", landbridge$categoryKey());
        if (!folders.contains(landbridgeSelectedSubcategory)) {
            landbridgeSelectedSubcategory = folders.isEmpty() ? CustomNpcSubcategoryStore.GENERAL : folders.get(0);
        }

        landbridgeSubcategories.setUnsortedList(folders);
        landbridgeSubcategories.setSelected(landbridgeSelectedSubcategory);
        LOGGER.debug("[Landbridge Subcategories][Dialog Pick] refresh category={} selected={} folders={} scrollList={}",
                selectedCategory.title + "#" + selectedCategory.id,
                landbridgeSelectedSubcategory,
                folders,
                landbridgeSubcategories.getList());
    }

    private void landbridge$filterDialogs() {
        if (scrollDialogs == null || selectedCategory == null || dialogData == null) {
            LOGGER.debug("[Landbridge Subcategories][Dialog Pick] filter skipped dialogScroll={} selectedCategory={} dialogData={}",
                    scrollDialogs != null, selectedCategory != null, dialogData != null);
            return;
        }

        List<String> filtered = new ArrayList<>();
        List<Map.Entry<String, Dialog>> entries = new ArrayList<>(dialogData.entrySet());
        entries.sort(Map.Entry.comparingByKey(String.CASE_INSENSITIVE_ORDER));
        for (Map.Entry<String, Dialog> entry : entries) {
            if (landbridgeSelectedSubcategory.equals(CustomNpcSubcategoryStore.getItemSubcategory("dialog", landbridge$categoryKey(), entry.getValue().id))) {
                filtered.add(entry.getKey());
            }
        }

        scrollDialogs.setList(filtered);
        if (selectedDialog != null && filtered.contains(selectedDialog.title)) {
            scrollDialogs.setSelected(selectedDialog.title);
        } else if (selectedDialog != null) {
            landbridge$clearDialogSelectionOnly();
        }
        LOGGER.debug("[Landbridge Subcategories][Dialog Pick] filter selected={} resultCount={} names={}",
                landbridgeSelectedSubcategory, filtered.size(), filtered);
    }

    private void landbridge$clearDialogSelectionOnly() {
        selectedDialog = null;
        if (scrollDialogs != null) {
            scrollDialogs.setSelected(NO_DIALOG_SELECTION);
        }
    }

    private String landbridge$categoryKey() {
        if (selectedCategory == null) {
            return "<none>";
        }
        return selectedCategory.id + ":" + selectedCategory.title;
    }

    private void landbridge$retainExistingCategories() {
        if (categoryData == null || categoryData.isEmpty()) {
            return;
        }

        Set<String> activeKeys = new LinkedHashSet<>();
        for (DialogCategory category : categoryData.values()) {
            activeKeys.add(category.id + ":" + category.title);
        }
        LOGGER.info("[Landbridge Subcategories][Dialog Pick] retain skipped on init; activeKeys={} store is changed only on explicit category remove",
                activeKeys);
    }
}
