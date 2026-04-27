package com.example.examplemod.mixin;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.example.examplemod.CustomNpcSubcategoryStore;
import com.mojang.logging.LogUtils;

import net.minecraft.client.gui.screens.Screen;
import noppes.npcs.client.gui.select.GuiQuestSelection;
import noppes.npcs.controllers.data.Quest;
import noppes.npcs.controllers.data.QuestCategory;
import noppes.npcs.shared.client.gui.components.GuiBasic;
import noppes.npcs.shared.client.gui.components.GuiCustomScrollNop;
import noppes.npcs.shared.client.gui.listeners.ICustomScrollListener;

@Mixin(value = GuiQuestSelection.class, remap = false)
public abstract class GuiQuestSelectionMixin extends GuiBasic implements ICustomScrollListener {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int SUB_SCROLL_ID = 9350;
    private static final int SUB_LABEL_ID = 9351;
    private static final String NO_QUEST_SELECTION = "__landbridge_no_quest_selection__";

    @Shadow private HashMap<String, QuestCategory> categoryData;
    @Shadow private HashMap<String, Quest> questData;
    @Shadow private GuiCustomScrollNop scrollCategories;
    @Shadow private GuiCustomScrollNop scrollQuests;
    @Shadow private QuestCategory selectedCategory;
    @Shadow public Quest selectedQuest;

    private GuiCustomScrollNop landbridgeSubcategories;
    private String landbridgeSelectedSubcategory = CustomNpcSubcategoryStore.GENERAL;

    @Inject(method = "m_7856_", at = @At("TAIL"))
    private void landbridge$initSubcategories(CallbackInfo ci) {
        LOGGER.debug("[Landbridge Subcategories][Quest Pick] init selectedCategory={} categoryCount={} questCount={}",
                selectedCategory != null ? selectedCategory.title + "#" + selectedCategory.id : "<none>",
                categoryData != null ? categoryData.size() : -1,
                questData != null ? questData.size() : -1);
        landbridge$layoutColumns();
        landbridge$refreshSubcategories();
        landbridge$filterQuests();
    }

    @Inject(method = "scrollClicked", at = @At("HEAD"), cancellable = true)
    private void landbridge$folderScrollClicked(double mouseX, double mouseY, int mouseButton, GuiCustomScrollNop scroll, CallbackInfo ci) {
        if (scroll == landbridgeSubcategories || scroll.id == SUB_SCROLL_ID) {
            GuiCustomScrollNop folderScroll = scroll.id == SUB_SCROLL_ID ? scroll : landbridgeSubcategories;
            String selected = folderScroll.getSelected();
            if (selected != null && !selected.isBlank()) {
                landbridgeSelectedSubcategory = selected;
            }
            landbridge$clearQuestSelectionOnly();
            LOGGER.debug("[Landbridge Subcategories][Quest Pick] folder clicked selected={} rawSelected={} scrollId={}",
                    landbridgeSelectedSubcategory,
                    selected,
                    scroll.id);
            landbridge$filterQuests();
            landbridge$refreshSubcategories();
            ci.cancel();
        }
    }

    @Inject(method = "scrollClicked", at = @At("TAIL"))
    private void landbridge$afterScrollClicked(double mouseX, double mouseY, int mouseButton, GuiCustomScrollNop scroll, CallbackInfo ci) {
        if (scroll == scrollCategories) {
            LOGGER.debug("[Landbridge Subcategories][Quest Pick] category clicked selectedCategory={}",
                    selectedCategory != null ? selectedCategory.title + "#" + selectedCategory.id : "<none>");
            landbridgeSelectedSubcategory = CustomNpcSubcategoryStore.GENERAL;
            landbridge$refreshSubcategories();
            landbridge$filterQuests();
            landbridge$clearQuestSelectionOnly();
        }
    }

    private void landbridge$layoutColumns() {
        if (scrollCategories == null || scrollQuests == null) {
            LOGGER.debug("[Landbridge Subcategories][Quest Pick] layout skipped categoryScroll={} questScroll={}",
                    scrollCategories != null, scrollQuests != null);
            return;
        }

        int left = scrollCategories.guiLeft;
        int top = scrollCategories.guiTop;
        int right = scrollQuests.guiLeft + scrollQuests.getWidth();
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

        scrollQuests.guiLeft = left + (columnWidth + gap) * 2;
        scrollQuests.guiTop = top;
        scrollQuests.setSize(columnWidth, height);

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
            getLabel(1).setX(scrollQuests.guiLeft + 4);
            getLabel(1).setY(guiTop + 4);
        }

        LOGGER.debug("[Landbridge Subcategories][Quest Pick] layout left={} top={} right={} width={} height={} folderRegistered={} visible={}",
                left, top, right, columnWidth, height, getScroll(SUB_SCROLL_ID) != null, landbridgeSubcategories.visible);
    }

    private void landbridge$refreshSubcategories() {
        if (landbridgeSubcategories == null) {
            return;
        }

        if (selectedCategory == null) {
            landbridgeSubcategories.clear();
            return;
        }

        List<String> folders = CustomNpcSubcategoryStore.getSubcategories("quest", landbridge$categoryKey());
        if (!folders.contains(landbridgeSelectedSubcategory)) {
            landbridgeSelectedSubcategory = folders.isEmpty() ? CustomNpcSubcategoryStore.GENERAL : folders.get(0);
        }

        landbridgeSubcategories.setUnsortedList(folders);
        landbridgeSubcategories.setSelected(landbridgeSelectedSubcategory);
        LOGGER.debug("[Landbridge Subcategories][Quest Pick] refresh category={} selected={} folders={} scrollList={}",
                selectedCategory.title + "#" + selectedCategory.id,
                landbridgeSelectedSubcategory,
                folders,
                landbridgeSubcategories.getList());
    }

    private void landbridge$filterQuests() {
        if (scrollQuests == null || selectedCategory == null || questData == null) {
            LOGGER.debug("[Landbridge Subcategories][Quest Pick] filter skipped questScroll={} selectedCategory={} questData={}",
                    scrollQuests != null, selectedCategory != null, questData != null);
            return;
        }

        List<String> filtered = new ArrayList<>();
        List<Map.Entry<String, Quest>> entries = new ArrayList<>(questData.entrySet());
        entries.sort(Map.Entry.comparingByKey(String.CASE_INSENSITIVE_ORDER));
        for (Map.Entry<String, Quest> entry : entries) {
            if (landbridgeSelectedSubcategory.equals(CustomNpcSubcategoryStore.getItemSubcategory("quest", landbridge$categoryKey(), entry.getValue().id))) {
                filtered.add(entry.getKey());
            }
        }

        scrollQuests.setList(filtered);
        if (selectedQuest != null && filtered.contains(selectedQuest.title)) {
            scrollQuests.setSelected(selectedQuest.title);
        } else if (selectedQuest != null) {
            landbridge$clearQuestSelectionOnly();
        }
        LOGGER.debug("[Landbridge Subcategories][Quest Pick] filter selected={} resultCount={} names={}",
                landbridgeSelectedSubcategory, filtered.size(), filtered);
    }

    private void landbridge$clearQuestSelectionOnly() {
        selectedQuest = null;
        if (scrollQuests != null) {
            scrollQuests.setSelected(NO_QUEST_SELECTION);
        }
    }

    private String landbridge$categoryKey() {
        if (selectedCategory == null) {
            return "<none>";
        }
        return selectedCategory.id + ":" + selectedCategory.title;
    }
}
