package com.example.examplemod.mixin;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.example.examplemod.CustomNpcSubcategoryStore;
import com.example.examplemod.LandbridgeConfirmDeleteSubGui;
import com.mojang.logging.LogUtils;

import net.minecraft.client.gui.screens.Screen;
import noppes.npcs.client.gui.SubGuiEditText;
import noppes.npcs.client.gui.global.GuiNPCManageQuest;
import noppes.npcs.client.gui.util.GuiNPCInterface2;
import noppes.npcs.controllers.QuestController;
import noppes.npcs.controllers.data.Quest;
import noppes.npcs.controllers.data.QuestCategory;
import noppes.npcs.entity.EntityNPCInterface;
import noppes.npcs.shared.client.gui.components.GuiButtonNop;
import noppes.npcs.shared.client.gui.components.GuiCustomScrollNop;
import noppes.npcs.shared.client.gui.listeners.ICustomScrollListener;
import noppes.npcs.shared.client.gui.listeners.IGuiInterface;

@Mixin(value = GuiNPCManageQuest.class, remap = false)
public abstract class GuiNPCManageQuestMixin extends GuiNPCInterface2 implements ICustomScrollListener {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int SUB_SCROLL_ID = 9300;
    private static final int SUB_ADD_ID = 9301;
    private static final int SUB_EDIT_ID = 9302;
    private static final int SUB_REMOVE_ID = 9303;
    private static final int SUB_ADD_TEXT_ID = 9304;
    private static final int SUB_EDIT_TEXT_ID = 9305;
    private static final int SUB_LABEL_ID = 9306;
    private static final int SUB_COLUMN_LABEL_ID = 9307;
    private static final int SUB_REMOVE_CONFIRM_ID = 9308;
    private static final int QUEST_EDIT_ID = 13;
    private static final int QUEST_REMOVE_ID = 12;
    private static final int QUEST_ADD_ID = 11;
    private static final int CATEGORY_EDIT_ID = 3;
    private static final int CATEGORY_REMOVE_ID = 2;
    private static final int CATEGORY_ADD_ID = 1;
    private static final String NO_QUEST_SELECTION = "__landbridge_no_quest_selection__";

    @Shadow private HashMap<String, QuestCategory> categoryData;
    @Shadow private HashMap<String, Quest> questData;
    @Shadow private GuiCustomScrollNop scrollCategories;
    @Shadow private GuiCustomScrollNop scrollQuests;
    @Shadow private QuestCategory selectedCategory;
    @Shadow private Quest selectedQuest;

    private GuiCustomScrollNop landbridgeSubcategories;
    private String landbridgeSelectedSubcategory = CustomNpcSubcategoryStore.GENERAL;
    private String landbridgePendingQuestTitle;
    private String landbridgePendingQuestCategoryKey;
    private String landbridgePendingQuestSubcategory;
    private String landbridgePendingCategoryEditKey;
    private String landbridgePendingCategoryRemoveKey;

    protected GuiNPCManageQuestMixin(EntityNPCInterface npc) {
        super(npc);
    }

    @Inject(method = "m_7856_", at = @At("TAIL"))
    private void landbridge$initSubcategories(CallbackInfo ci) {
        LOGGER.info("[Landbridge Subcategories][Quest GUI] INIT category={} quest={} categoryDataKeys={} questDataNames={} storeKey={}",
                selectedCategory != null ? selectedCategory.title + "#" + selectedCategory.id : "<none>",
                selectedQuest != null ? selectedQuest.title + "#" + selectedQuest.id : "<none>",
                categoryData != null ? categoryData.keySet() : "<null>",
                questData != null ? questData.keySet() : "<null>",
                landbridge$categoryKey());
        landbridge$layoutColumns();
        landbridge$layoutSideButtons();
        landbridge$refreshSubcategories();
        landbridge$filterQuests();
        landbridge$addSubcategoryButtons();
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
            LOGGER.info("[Landbridge Subcategories][Quest GUI] FOLDER CLICK category={} selectedFolder={} rawSelected={} scrollList={} scrollId={}",
                    landbridge$categoryKey(),
                    landbridgeSelectedSubcategory,
                    selected,
                    folderScroll != null ? folderScroll.getList() : "<null>",
                    scroll.id);
            landbridge$filterQuests();
            landbridge$refreshSubcategories();
            ci.cancel();
        }
    }

    @Inject(method = "scrollClicked", at = @At("TAIL"))
    private void landbridge$afterScrollClicked(double mouseX, double mouseY, int mouseButton, GuiCustomScrollNop scroll, CallbackInfo ci) {
        if (scroll == scrollCategories) {
            LOGGER.info("[Landbridge Subcategories][Quest GUI] CATEGORY CLICK selectedCategory={} key={} categoryDataKeys={} questDataNames={}",
                    selectedCategory != null ? selectedCategory.title + "#" + selectedCategory.id : "<none>",
                    landbridge$categoryKey(),
                    categoryData != null ? categoryData.keySet() : "<null>",
                    questData != null ? questData.keySet() : "<null>");
            landbridgeSelectedSubcategory = CustomNpcSubcategoryStore.GENERAL;
            landbridge$refreshSubcategories();
            landbridge$filterQuests();
            landbridge$clearQuestSelectionOnly();
        }
    }

    @Inject(method = "buttonEvent", at = @At("HEAD"), cancellable = true)
    private void landbridge$buttonEvent(GuiButtonNop button, CallbackInfo ci) {
        LOGGER.debug("[Landbridge Subcategories][Quest GUI] buttonEvent id={} category={} folder={} quest={}",
                button.id,
                selectedCategory != null ? selectedCategory.title + "#" + selectedCategory.id : "<none>",
                landbridgeSelectedSubcategory,
                selectedQuest != null ? selectedQuest.title + "#" + selectedQuest.id : "<none>");

        if (button.id == SUB_ADD_ID) {
            setSubGui(new SubGuiEditText(SUB_ADD_TEXT_ID, "New Subcategory"));
            ci.cancel();
            return;
        }

        if (button.id == SUB_EDIT_ID) {
            if (landbridge$hasSelectedSubcategory()) {
                setSubGui(new SubGuiEditText(SUB_EDIT_TEXT_ID, landbridgeSelectedSubcategory));
            }
            ci.cancel();
            return;
        }

        if (button.id == SUB_REMOVE_ID) {
            if (selectedCategory != null && landbridge$hasSelectedSubcategory()) {
                setSubGui(new LandbridgeConfirmDeleteSubGui(SUB_REMOVE_CONFIRM_ID, landbridgeSelectedSubcategory));
            }
            ci.cancel();
            return;
        }

        if (button.id == QUEST_EDIT_ID || button.id == QUEST_REMOVE_ID) {
            if (!landbridge$isSelectedQuestVisible()) {
                LOGGER.info("[Landbridge Subcategories][Quest GUI] Quest button ignored; stale selectedQuest={}",
                        selectedQuest != null ? selectedQuest.title + "#" + selectedQuest.id : "<none>");
                landbridge$clearQuestSelectionOnly();
                ci.cancel();
                return;
            }
        }

        if (button.id == QUEST_ADD_ID) {
            landbridgePendingQuestCategoryKey = landbridge$categoryKey();
            landbridgePendingQuestSubcategory = landbridgeSelectedSubcategory;
            landbridgePendingQuestTitle = null;
            LOGGER.info("[Landbridge Subcategories][Quest GUI] Quest Add captured categoryKey={} folder={}",
                    landbridgePendingQuestCategoryKey, landbridgePendingQuestSubcategory);
        }

        if (button.id == CATEGORY_EDIT_ID && selectedCategory != null) {
            landbridgePendingCategoryEditKey = landbridge$categoryKey();
        }

        if (button.id == CATEGORY_REMOVE_ID && selectedCategory != null) {
            landbridgePendingCategoryRemoveKey = landbridge$categoryKey();
        }
    }

    @Inject(method = "subGuiClosed", at = @At("TAIL"))
    private void landbridge$subGuiClosed(Screen screen, CallbackInfo ci) {
        LOGGER.debug("[Landbridge Subcategories][Quest GUI] subGuiClosed screen={} category={} folder={} quest={}",
                screen != null ? screen.getClass().getName() : "<none>",
                selectedCategory != null ? selectedCategory.title + "#" + selectedCategory.id : "<none>",
                landbridgeSelectedSubcategory,
                selectedQuest != null ? selectedQuest.title + "#" + selectedQuest.id : "<none>");

        if (screen instanceof SubGuiEditText editText && !editText.cancelled
                && (editText.id == SUB_ADD_TEXT_ID || editText.id == SUB_EDIT_TEXT_ID)) {
            if (selectedCategory == null) {
                LOGGER.warn("[Landbridge Subcategories][Quest GUI] folder edit ignored; no selected category");
            } else if (editText.id == SUB_ADD_TEXT_ID) {
                CustomNpcSubcategoryStore.addSubcategory("quest", landbridge$categoryKey(), editText.text);
                landbridgeSelectedSubcategory = editText.text.trim();
            } else if (editText.id == SUB_EDIT_TEXT_ID && landbridge$hasSelectedSubcategory()) {
                CustomNpcSubcategoryStore.renameSubcategory("quest", landbridge$categoryKey(), landbridgeSelectedSubcategory, editText.text);
                landbridgeSelectedSubcategory = editText.text.trim();
            }
        }

        if (screen instanceof SubGuiEditText editText
                && editText.id == CATEGORY_EDIT_ID
                && !editText.cancelled
                && selectedCategory != null
                && landbridgePendingCategoryEditKey != null) {
            CustomNpcSubcategoryStore.renameCategory("quest", landbridgePendingCategoryEditKey, landbridge$categoryKey());
            landbridgePendingCategoryEditKey = null;
        }

        if (landbridgePendingCategoryRemoveKey != null
                && !landbridge$categoryKeyExists(landbridgePendingCategoryRemoveKey)) {
            CustomNpcSubcategoryStore.removeCategory("quest", landbridgePendingCategoryRemoveKey);
            landbridgePendingCategoryRemoveKey = null;
        }

        if (screen instanceof SubGuiEditText editText
                && editText.id == QUEST_ADD_ID
                && !editText.cancelled
                && selectedCategory != null
                && landbridgePendingQuestCategoryKey != null) {
            landbridgePendingQuestTitle = editText.text.trim();
            LOGGER.info("[Landbridge Subcategories][Quest GUI] QUEST ADD CLOSED title={} categoryKey={} folder={} knownQuests={}",
                    landbridgePendingQuestTitle,
                    landbridgePendingQuestCategoryKey,
                    landbridgePendingQuestSubcategory,
                    landbridge$allKnownQuests().stream().map(quest -> quest.title + "#" + quest.id + " cat=" + (quest.category != null ? quest.category.title + "#" + quest.category.id : "<none>")).toList());
            landbridge$assignPendingQuestIfPresent();
        }

        if (screen instanceof LandbridgeConfirmDeleteSubGui confirm
                && confirm.requestId == SUB_REMOVE_CONFIRM_ID
                && confirm.confirmed
                && selectedCategory != null
                && landbridge$hasSelectedSubcategory()) {
            CustomNpcSubcategoryStore.removeSubcategory("quest", landbridge$categoryKey(), landbridgeSelectedSubcategory);
            landbridgeSelectedSubcategory = landbridge$firstFolderOrGeneral();
        }

        if (screen instanceof SubGuiEditText editText
                && editText.id == QUEST_ADD_ID
                && !editText.cancelled
                && selectedCategory != null
                && selectedQuest != null
                && CustomNpcSubcategoryStore.GENERAL.equals(CustomNpcSubcategoryStore.getItemSubcategory("quest", landbridge$categoryKey(), selectedQuest.id))) {
            CustomNpcSubcategoryStore.assignItem("quest", landbridge$categoryKey(), selectedQuest.id, landbridgeSelectedSubcategory);
        }

        landbridge$refreshSubcategories();
        landbridge$filterQuests();
    }

    private void landbridge$layoutColumns() {
        if (scrollCategories == null || scrollQuests == null) {
            LOGGER.debug("[Landbridge Subcategories][Quest GUI] layout skipped; scrollCategories or scrollQuests is null");
            return;
        }

        int left = scrollCategories.guiLeft;
        int top = scrollCategories.guiTop;
        int right = scrollQuests.guiLeft + scrollQuests.getWidth();
        int height = scrollCategories.getHeight();
        int gap = 4;
        int columnWidth = Math.max(100, (right - left - gap * 2) / 3);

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
        landbridge$layoutColumnLabels();
    }

    private void landbridge$layoutColumnLabels() {
        if (getLabel(1) != null && scrollQuests != null) {
            getLabel(1).setX(scrollQuests.guiLeft + 4);
            getLabel(1).setY(guiTop + 4);
        }

        if (landbridgeSubcategories == null) {
            return;
        }

        if (getLabel(SUB_COLUMN_LABEL_ID) == null) {
            addLabel(new noppes.npcs.shared.client.gui.components.GuiLabel(
                    SUB_COLUMN_LABEL_ID,
                    "Folders",
                    landbridgeSubcategories.guiLeft + 4,
                    guiTop + 4));
        } else {
            getLabel(SUB_COLUMN_LABEL_ID).setX(landbridgeSubcategories.guiLeft + 4);
            getLabel(SUB_COLUMN_LABEL_ID).setY(guiTop + 4);
        }
    }

    private void landbridge$layoutSideButtons() {
        int x = guiLeft + 356;
        int width = 56;
        int height = 15;

        landbridge$moveButton(QUEST_EDIT_ID, x, guiTop + 16, width, height);
        landbridge$moveButton(QUEST_REMOVE_ID, x, guiTop + 33, width, height);
        landbridge$moveButton(QUEST_ADD_ID, x, guiTop + 50, width, height);

        landbridge$moveButton(SUB_EDIT_ID, x, guiTop + 88, width, height);
        landbridge$moveButton(SUB_REMOVE_ID, x, guiTop + 105, width, height);
        landbridge$moveButton(SUB_ADD_ID, x, guiTop + 122, width, height);

        landbridge$moveButton(CATEGORY_EDIT_ID, x, guiTop + 158, width, height);
        landbridge$moveButton(CATEGORY_REMOVE_ID, x, guiTop + 175, width, height);
        landbridge$moveButton(CATEGORY_ADD_ID, x, guiTop + 192, width, height);

        if (getLabel(SUB_LABEL_ID) == null) {
            addLabel(new noppes.npcs.shared.client.gui.components.GuiLabel(SUB_LABEL_ID, "Folders", x, guiTop + 76));
        } else {
            getLabel(SUB_LABEL_ID).setX(x);
            getLabel(SUB_LABEL_ID).setY(guiTop + 76);
        }

        if (getLabel(2) != null) {
            getLabel(2).setX(x);
            getLabel(2).setY(guiTop + 146);
        }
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
        LOGGER.info("[Landbridge Subcategories][Quest GUI] REFRESH FOLDERS category={} key={} selected={} folders={} scrollList={}",
                selectedCategory.title + "#" + selectedCategory.id,
                landbridge$categoryKey(),
                landbridgeSelectedSubcategory,
                folders,
                landbridgeSubcategories.getList());
    }

    private void landbridge$filterQuests() {
        if (scrollQuests == null || selectedCategory == null) {
            LOGGER.debug("[Landbridge Subcategories][Quest GUI] filter skipped scrollQuests={} selectedCategory={} questData={}",
                    scrollQuests != null, selectedCategory != null, questData != null);
            return;
        }

        landbridge$assignPendingQuestIfPresent();
        List<String> filtered = new ArrayList<>();
        List<Map.Entry<String, Quest>> entries = landbridge$questEntries();
        List<String> decisions = new ArrayList<>();
        for (Map.Entry<String, Quest> entry : entries) {
            String itemFolder = CustomNpcSubcategoryStore.getItemSubcategory("quest", landbridge$categoryKey(), entry.getValue().id);
            decisions.add(entry.getKey() + "#" + entry.getValue().id + " -> " + itemFolder);
            if (landbridgeSelectedSubcategory.equals(itemFolder)) {
                filtered.add(entry.getKey());
            }
        }
        scrollQuests.setList(filtered);
        if (selectedQuest != null && filtered.contains(selectedQuest.title)) {
            scrollQuests.setSelected(selectedQuest.title);
        } else {
            landbridge$clearQuestSelectionOnly();
        }
        LOGGER.info("[Landbridge Subcategories][Quest GUI] FILTER category={} key={} selectedFolder={} sourceCount={} decisions={} resultCount={} resultNames={} selectedQuestAfter={}",
                selectedCategory.title + "#" + selectedCategory.id,
                landbridge$categoryKey(),
                landbridgeSelectedSubcategory,
                entries.size(),
                decisions,
                filtered.size(),
                filtered,
                selectedQuest != null ? selectedQuest.title + "#" + selectedQuest.id : "<none>");
    }

    private void landbridge$addSubcategoryButtons() {
        if (landbridgeSubcategories == null) {
            return;
        }

        if (getButton(SUB_EDIT_ID) == null) {
            addButton(new GuiButtonNop((IGuiInterface) (Object) this, SUB_EDIT_ID, guiLeft + 356, guiTop + 88, 56, 15, "Edit"));
            addButton(new GuiButtonNop((IGuiInterface) (Object) this, SUB_REMOVE_ID, guiLeft + 356, guiTop + 105, 56, 15, "Remove"));
            addButton(new GuiButtonNop((IGuiInterface) (Object) this, SUB_ADD_ID, guiLeft + 356, guiTop + 122, 56, 15, "Add"));
            LOGGER.info("[Landbridge Subcategories][Quest GUI] created folder buttons");
        }

        landbridge$layoutSideButtons();
    }

    private void landbridge$moveButton(int id, int x, int y, int width, int height) {
        GuiButtonNop button = getButton(id);
        if (button == null) {
            return;
        }

        button.setX(x);
        button.setY(y);
        button.setWidth(width);
        button.setHeight(height);
    }

    private void landbridge$clearQuestSelectionOnly() {
        selectedQuest = null;
        if (scrollQuests != null) {
            scrollQuests.setSelected(NO_QUEST_SELECTION);
        }
    }

    private boolean landbridge$hasSelectedSubcategory() {
        return selectedCategory != null
                && landbridgeSelectedSubcategory != null
                && !landbridgeSelectedSubcategory.isBlank();
    }

    private String landbridge$categoryKey() {
        if (selectedCategory == null) {
            return "<none>";
        }
        return selectedCategory.id + ":" + selectedCategory.title;
    }

    private String landbridge$firstFolderOrGeneral() {
        if (selectedCategory == null) {
            return CustomNpcSubcategoryStore.GENERAL;
        }
        List<String> folders = CustomNpcSubcategoryStore.getSubcategories("quest", landbridge$categoryKey());
        return folders.isEmpty() ? CustomNpcSubcategoryStore.GENERAL : folders.get(0);
    }

    private boolean landbridge$isSelectedQuestVisible() {
        return selectedQuest != null
                && selectedCategory != null
                && selectedQuest.category == selectedCategory
                && landbridgeSelectedSubcategory.equals(CustomNpcSubcategoryStore.getItemSubcategory(
                        "quest",
                        landbridge$categoryKey(),
                        selectedQuest.id));
    }

    private boolean landbridge$categoryKeyExists(String categoryKey) {
        if (categoryKey == null || categoryData == null) {
            return false;
        }

        for (QuestCategory category : categoryData.values()) {
            if ((category.id + ":" + category.title).equals(categoryKey)) {
                return true;
            }
        }
        return false;
    }

    private void landbridge$assignPendingQuestIfPresent() {
        if (landbridgePendingQuestTitle == null
                || landbridgePendingQuestCategoryKey == null
                || landbridgePendingQuestSubcategory == null
                || selectedCategory == null
                || !landbridgePendingQuestCategoryKey.equals(landbridge$categoryKey())) {
            return;
        }

        for (Quest quest : landbridge$allKnownQuests()) {
            if (quest.title.equals(landbridgePendingQuestTitle)
                    || quest.title.startsWith(landbridgePendingQuestTitle)) {
                CustomNpcSubcategoryStore.assignItem(
                        "quest",
                        landbridgePendingQuestCategoryKey,
                        quest.id,
                        landbridgePendingQuestSubcategory);
                LOGGER.info("[Landbridge Subcategories][Quest GUI] assigned pending quest {}#{} to folder={}",
                        quest.title, quest.id, landbridgePendingQuestSubcategory);
                landbridgePendingQuestTitle = null;
                landbridgePendingQuestCategoryKey = null;
                landbridgePendingQuestSubcategory = null;
                return;
            }
        }
        LOGGER.info("[Landbridge Subcategories][Quest GUI] pending quest not found yet title={} categoryKey={} folder={}",
                landbridgePendingQuestTitle,
                landbridgePendingQuestCategoryKey,
                landbridgePendingQuestSubcategory);
    }

    private List<Map.Entry<String, Quest>> landbridge$questEntries() {
        Map<String, Quest> source = new LinkedHashMap<>();

        if (selectedCategory != null && selectedCategory.quests != null) {
            for (Quest quest : selectedCategory.quests.values()) {
                if (quest != null) {
                    source.put(quest.title, quest);
                }
            }
        }

        if (questData != null) {
            for (Quest quest : questData.values()) {
                if (landbridge$belongsToSelectedCategory(quest) || landbridge$hasStoredCategoryAssignment(quest)) {
                    source.putIfAbsent(quest.title, quest);
                }
            }
        }

        if (QuestController.instance != null && QuestController.instance.quests != null) {
            for (Quest quest : QuestController.instance.quests.values()) {
                if (landbridge$belongsToSelectedCategory(quest) || landbridge$hasStoredCategoryAssignment(quest)) {
                    source.putIfAbsent(quest.title, quest);
                }
            }
        }

        List<Map.Entry<String, Quest>> entries = new ArrayList<>(source.entrySet());
        entries.sort(Map.Entry.comparingByKey(String.CASE_INSENSITIVE_ORDER));
        LOGGER.info("[Landbridge Subcategories][Quest GUI] SOURCE category={} key={} selectedCategoryQuests={} questData={} controllerCount={} source={}",
                selectedCategory != null ? selectedCategory.title + "#" + selectedCategory.id : "<none>",
                landbridge$categoryKey(),
                selectedCategory != null && selectedCategory.quests != null ? selectedCategory.quests.values().stream().map(quest -> quest.title + "#" + quest.id).toList() : "<null>",
                questData != null ? questData.values().stream().map(quest -> quest.title + "#" + quest.id + " cat=" + (quest.category != null ? quest.category.title + "#" + quest.category.id : "<none>")).toList() : "<null>",
                QuestController.instance != null && QuestController.instance.quests != null ? QuestController.instance.quests.size() : -1,
                entries.stream().map(entry -> entry.getKey() + "#" + entry.getValue().id).toList());
        return entries;
    }

    private boolean landbridge$belongsToSelectedCategory(Quest quest) {
        if (quest == null || selectedCategory == null || quest.category == null) {
            return false;
        }
        return quest.category == selectedCategory || quest.category.id == selectedCategory.id;
    }

    private boolean landbridge$hasStoredCategoryAssignment(Quest quest) {
        return quest != null
                && selectedCategory != null
                && CustomNpcSubcategoryStore.hasItemAssignment("quest", landbridge$categoryKey(), quest.id);
    }

    private List<Quest> landbridge$allKnownQuests() {
        Map<Integer, Quest> source = new LinkedHashMap<>();

        if (selectedCategory != null && selectedCategory.quests != null) {
            for (Quest quest : selectedCategory.quests.values()) {
                if (quest != null) {
                    source.put(quest.id, quest);
                }
            }
        }

        if (questData != null) {
            for (Quest quest : questData.values()) {
                if (quest != null) {
                    source.putIfAbsent(quest.id, quest);
                }
            }
        }

        if (QuestController.instance != null && QuestController.instance.quests != null) {
            for (Quest quest : QuestController.instance.quests.values()) {
                if (quest != null) {
                    source.putIfAbsent(quest.id, quest);
                }
            }
        }

        return new ArrayList<>(source.values());
    }
}
