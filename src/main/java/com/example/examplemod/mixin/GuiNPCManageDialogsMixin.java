package com.example.examplemod.mixin;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.slf4j.Logger;

import com.example.examplemod.CustomNpcSubcategoryStore;
import com.example.examplemod.LandbridgeConfirmDeleteSubGui;
import com.mojang.logging.LogUtils;

import net.minecraft.client.gui.screens.Screen;
import noppes.npcs.client.gui.SubGuiEditText;
import noppes.npcs.client.gui.global.GuiNPCManageDialogs;
import noppes.npcs.client.gui.util.GuiNPCInterface2;
import noppes.npcs.controllers.DialogController;
import noppes.npcs.controllers.data.Dialog;
import noppes.npcs.controllers.data.DialogCategory;
import noppes.npcs.entity.EntityNPCInterface;
import noppes.npcs.shared.client.gui.components.GuiButtonNop;
import noppes.npcs.shared.client.gui.components.GuiCustomScrollNop;
import noppes.npcs.shared.client.gui.listeners.ICustomScrollListener;
import noppes.npcs.shared.client.gui.listeners.IGuiInterface;

@Mixin(value = GuiNPCManageDialogs.class, remap = false)
public abstract class GuiNPCManageDialogsMixin extends GuiNPCInterface2 implements ICustomScrollListener {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int SUB_SCROLL_ID = 9400;
    private static final int SUB_ADD_ID = 9401;
    private static final int SUB_EDIT_ID = 9402;
    private static final int SUB_REMOVE_ID = 9403;
    private static final int SUB_ADD_TEXT_ID = 9404;
    private static final int SUB_EDIT_TEXT_ID = 9405;
    private static final int SUB_LABEL_ID = 9406;
    private static final int SUB_COLUMN_LABEL_ID = 9407;
    private static final int SUB_REMOVE_CONFIRM_ID = 9408;
    private static final int DIALOG_EDIT_ID = 13;
    private static final int DIALOG_REMOVE_ID = 12;
    private static final int DIALOG_ADD_ID = 11;
    private static final int CATEGORY_EDIT_ID = 3;
    private static final int CATEGORY_REMOVE_ID = 2;
    private static final int CATEGORY_ADD_ID = 1;
    private static final String NO_DIALOG_SELECTION = "__landbridge_no_dialog_selection__";

    @Shadow private HashMap<String, DialogCategory> categoryData;
    @Shadow private HashMap<String, Dialog> dialogData;
    @Shadow private GuiCustomScrollNop scrollCategories;
    @Shadow private GuiCustomScrollNop scrollDialogs;
    @Shadow private DialogCategory selectedCategory;
    @Shadow private Dialog selectedDialog;

    private GuiCustomScrollNop landbridgeSubcategories;
    private String landbridgeSelectedSubcategory = CustomNpcSubcategoryStore.GENERAL;
    private String landbridgePendingDialogTitle;
    private String landbridgePendingDialogCategoryKey;
    private String landbridgePendingDialogSubcategory;
    private String landbridgePendingCategoryEditKey;
    private String landbridgePendingCategoryRemoveKey;

    protected GuiNPCManageDialogsMixin(EntityNPCInterface npc) {
        super(npc);
    }

    @Inject(method = "m_7856_", at = @At("TAIL"))
    private void landbridge$initSubcategories(CallbackInfo ci) {
        LOGGER.info("[Landbridge Subcategories][Dialog GUI] INIT category={} dialog={} categoryDataKeys={} dialogDataNames={} storeKey={}",
                selectedCategory != null ? selectedCategory.title + "#" + selectedCategory.id : "<none>",
                selectedDialog != null ? selectedDialog.title + "#" + selectedDialog.id : "<none>",
                categoryData != null ? categoryData.keySet() : "<null>",
                dialogData != null ? dialogData.keySet() : "<null>",
                landbridge$categoryKey());
        landbridge$layoutColumns();
        landbridge$layoutSideButtons();
        landbridge$refreshSubcategories();
        landbridge$filterDialogs();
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
            LOGGER.info("[Landbridge Subcategories][Dialog GUI] FOLDER CLICK category={} selectedFolder={} rawSelected={} scrollList={} scrollId={}",
                    landbridge$categoryKey(),
                    landbridgeSelectedSubcategory,
                    selected,
                    folderScroll != null ? folderScroll.getList() : "<null>",
                    scroll.id);
            landbridge$filterDialogs();
            landbridge$refreshSubcategories();
            ci.cancel();
        }
    }

    @Inject(method = "scrollClicked", at = @At("TAIL"))
    private void landbridge$afterScrollClicked(double mouseX, double mouseY, int mouseButton, GuiCustomScrollNop scroll, CallbackInfo ci) {
        if (scroll == scrollCategories) {
            LOGGER.info("[Landbridge Subcategories][Dialog GUI] CATEGORY CLICK selectedCategory={} key={} categoryDataKeys={} dialogDataNames={}",
                    selectedCategory != null ? selectedCategory.title + "#" + selectedCategory.id : "<none>",
                    landbridge$categoryKey(),
                    categoryData != null ? categoryData.keySet() : "<null>",
                    dialogData != null ? dialogData.keySet() : "<null>");
            selectedDialog = null;
            landbridgeSelectedSubcategory = CustomNpcSubcategoryStore.GENERAL;
            landbridge$refreshSubcategories();
            landbridge$filterDialogs();
            landbridge$clearDialogSelectionOnly();
        }
    }

    @Inject(method = "buttonEvent", at = @At("HEAD"), cancellable = true)
    private void landbridge$buttonEvent(GuiButtonNop button, CallbackInfo ci) {
        LOGGER.debug("[Landbridge Subcategories][Dialog GUI] buttonEvent id={} category={} folder={} dialog={}",
                button.id,
                selectedCategory != null ? selectedCategory.title + "#" + selectedCategory.id : "<none>",
                landbridgeSelectedSubcategory,
                selectedDialog != null ? selectedDialog.title + "#" + selectedDialog.id : "<none>");

        if (button.id == SUB_ADD_ID) {
            LOGGER.info("[Landbridge Subcategories][Dialog GUI] Folder Add clicked selectedCategory={}",
                    selectedCategory != null ? selectedCategory.title + "#" + selectedCategory.id : "<none>");
            setSubGui(new SubGuiEditText(SUB_ADD_TEXT_ID, "New Subcategory"));
            ci.cancel();
            return;
        }

        if (button.id == SUB_EDIT_ID) {
            LOGGER.info("[Landbridge Subcategories][Dialog GUI] Edit clicked selectedSubcategory={}",
                    landbridgeSelectedSubcategory);
            if (landbridge$hasSelectedSubcategory()) {
                setSubGui(new SubGuiEditText(SUB_EDIT_TEXT_ID, landbridgeSelectedSubcategory));
            }
            ci.cancel();
            return;
        }

        if (button.id == SUB_REMOVE_ID) {
            LOGGER.info("[Landbridge Subcategories][Dialog GUI] Remove clicked selectedSubcategory={}",
                    landbridgeSelectedSubcategory);
            if (selectedCategory != null && landbridge$hasSelectedSubcategory()) {
                setSubGui(new LandbridgeConfirmDeleteSubGui(SUB_REMOVE_CONFIRM_ID, landbridgeSelectedSubcategory));
            } else {
                LOGGER.info("[Landbridge Subcategories][Dialog GUI] Remove ignored; no editable folder selected");
            }
            ci.cancel();
            return;
        }

        if (button.id == DIALOG_EDIT_ID || button.id == DIALOG_REMOVE_ID) {
            if (!landbridge$isSelectedDialogVisible()) {
                LOGGER.info("[Landbridge Subcategories][Dialog GUI] Dialog button ignored; stale selectedDialog={}",
                        selectedDialog != null ? selectedDialog.title + "#" + selectedDialog.id : "<none>");
                landbridge$clearDialogSelectionOnly();
                ci.cancel();
                return;
            }
        }

        if (button.id == DIALOG_ADD_ID) {
            landbridgePendingDialogCategoryKey = landbridge$categoryKey();
            landbridgePendingDialogSubcategory = landbridgeSelectedSubcategory;
            landbridgePendingDialogTitle = null;
            LOGGER.info("[Landbridge Subcategories][Dialog GUI] Dialog Add captured categoryKey={} folder={}",
                    landbridgePendingDialogCategoryKey, landbridgePendingDialogSubcategory);
        }

        if (button.id == CATEGORY_EDIT_ID && selectedCategory != null) {
            landbridgePendingCategoryEditKey = landbridge$categoryKey();
            LOGGER.info("[Landbridge Subcategories][Dialog GUI] Category Edit captured oldKey={}",
                    landbridgePendingCategoryEditKey);
        }

        if (button.id == CATEGORY_REMOVE_ID && selectedCategory != null) {
            landbridgePendingCategoryRemoveKey = landbridge$categoryKey();
            LOGGER.info("[Landbridge Subcategories][Dialog GUI] Category Remove captured key={}",
                    landbridgePendingCategoryRemoveKey);
        }
    }

    @Inject(method = "subGuiClosed", at = @At("TAIL"))
    private void landbridge$subGuiClosed(Screen screen, CallbackInfo ci) {
        LOGGER.debug("[Landbridge Subcategories][Dialog GUI] subGuiClosed screen={} category={} folder={} dialog={}",
                screen != null ? screen.getClass().getName() : "<none>",
                selectedCategory != null ? selectedCategory.title + "#" + selectedCategory.id : "<none>",
                landbridgeSelectedSubcategory,
                selectedDialog != null ? selectedDialog.title + "#" + selectedDialog.id : "<none>");

        if (screen instanceof SubGuiEditText editText && !editText.cancelled
                && (editText.id == SUB_ADD_TEXT_ID || editText.id == SUB_EDIT_TEXT_ID)) {
            LOGGER.info("[Landbridge Subcategories][Dialog GUI] subGuiClosed editText id={} text={}",
                    editText.id, editText.text);
            if (selectedCategory == null) {
                LOGGER.warn("[Landbridge Subcategories][Dialog GUI] subcategory edit ignored; no selected vanilla category");
            } else if (editText.id == SUB_ADD_TEXT_ID) {
                CustomNpcSubcategoryStore.addSubcategory("dialog", landbridge$categoryKey(), editText.text);
                landbridgeSelectedSubcategory = editText.text.trim();
            } else if (editText.id == SUB_EDIT_TEXT_ID && landbridge$hasSelectedSubcategory()) {
                CustomNpcSubcategoryStore.renameSubcategory("dialog", landbridge$categoryKey(), landbridgeSelectedSubcategory, editText.text);
                landbridgeSelectedSubcategory = editText.text.trim();
            }
        }

        if (screen instanceof SubGuiEditText editText
                && editText.id == CATEGORY_EDIT_ID
                && !editText.cancelled
                && selectedCategory != null
                && landbridgePendingCategoryEditKey != null) {
            String newKey = landbridge$categoryKey();
            CustomNpcSubcategoryStore.renameCategory("dialog", landbridgePendingCategoryEditKey, newKey);
            landbridgePendingCategoryEditKey = null;
        }

        if (landbridgePendingCategoryRemoveKey != null
                && !landbridge$categoryKeyExists(landbridgePendingCategoryRemoveKey)) {
            CustomNpcSubcategoryStore.removeCategory("dialog", landbridgePendingCategoryRemoveKey);
            landbridgePendingCategoryRemoveKey = null;
        }

        if (screen instanceof SubGuiEditText editText
                && editText.id == DIALOG_ADD_ID
                && !editText.cancelled
                && selectedCategory != null
                && landbridgePendingDialogCategoryKey != null) {
            landbridgePendingDialogTitle = editText.text.trim();
            LOGGER.info("[Landbridge Subcategories][Dialog GUI] DIALOG ADD CLOSED title={} categoryKey={} folder={} knownDialogs={}",
                    landbridgePendingDialogTitle,
                    landbridgePendingDialogCategoryKey,
                    landbridgePendingDialogSubcategory,
                    landbridge$allKnownDialogs().stream().map(dialog -> dialog.title + "#" + dialog.id + " cat=" + (dialog.category != null ? dialog.category.title + "#" + dialog.category.id : "<none>")).toList());
            landbridge$assignPendingDialogIfPresent();
        }

        if (screen instanceof LandbridgeConfirmDeleteSubGui confirm
                && confirm.requestId == SUB_REMOVE_CONFIRM_ID
                && confirm.confirmed
                && selectedCategory != null
                && landbridge$hasSelectedSubcategory()) {
            LOGGER.info("[Landbridge Subcategories][Dialog GUI] confirmed folder delete selectedSubcategory={}",
                    landbridgeSelectedSubcategory);
            CustomNpcSubcategoryStore.removeSubcategory("dialog", landbridge$categoryKey(), landbridgeSelectedSubcategory);
            landbridgeSelectedSubcategory = landbridge$firstFolderOrGeneral();
        }

        if (screen instanceof SubGuiEditText editText
                && editText.id == DIALOG_ADD_ID
                && !editText.cancelled
                && selectedCategory != null
                && selectedDialog != null
                && CustomNpcSubcategoryStore.GENERAL.equals(CustomNpcSubcategoryStore.getItemSubcategory("dialog", landbridge$categoryKey(), selectedDialog.id))) {
            LOGGER.info("[Landbridge Subcategories][Dialog GUI] assigning new selectedDialog={} to subcategory={}",
                    selectedDialog.title + "#" + selectedDialog.id, landbridgeSelectedSubcategory);
            CustomNpcSubcategoryStore.assignItem("dialog", landbridge$categoryKey(), selectedDialog.id, landbridgeSelectedSubcategory);
        }

        landbridge$refreshSubcategories();
        landbridge$filterDialogs();
    }

    private void landbridge$layoutColumns() {
        if (scrollCategories == null || scrollDialogs == null) {
            LOGGER.debug("[Landbridge Subcategories][Dialog GUI] layout skipped; scrollCategories or scrollDialogs is null");
            return;
        }

        int left = scrollCategories.guiLeft;
        int top = scrollCategories.guiTop;
        int right = scrollDialogs.guiLeft + scrollDialogs.getWidth();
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

        scrollDialogs.guiLeft = left + (columnWidth + gap) * 2;
        scrollDialogs.guiTop = top;
        scrollDialogs.setSize(columnWidth, height);
        landbridge$layoutColumnLabels();
        LOGGER.debug("[Landbridge Subcategories][Dialog GUI] layoutColumns left={} top={} columnWidth={} height={} folderScrollRegistered={} visible={}",
                left, top, columnWidth, height, getScroll(SUB_SCROLL_ID) != null, landbridgeSubcategories.visible);
    }

    private void landbridge$layoutColumnLabels() {
        if (getLabel(1) != null && scrollDialogs != null) {
            getLabel(1).setX(scrollDialogs.guiLeft + 4);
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

        LOGGER.debug("[Landbridge Subcategories][Dialog GUI] layoutColumnLabels folderLabelX={} dialogLabelX={}",
                landbridgeSubcategories.guiLeft + 4,
                scrollDialogs != null ? scrollDialogs.guiLeft + 4 : -1);
    }

    private void landbridge$layoutSideButtons() {
        int x = guiLeft + 356;
        int width = 56;
        int height = 15;
        int row = 17;

        landbridge$moveButton(DIALOG_EDIT_ID, x, guiTop + 16, width, height);
        landbridge$moveButton(DIALOG_REMOVE_ID, x, guiTop + 33, width, height);
        landbridge$moveButton(DIALOG_ADD_ID, x, guiTop + 50, width, height);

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

        LOGGER.debug("[Landbridge Subcategories][Dialog GUI] layoutSideButtons x={} width={} height={} row={}",
                x, width, height, row);
    }

    private void landbridge$refreshSubcategories() {
        if (landbridgeSubcategories == null) {
            LOGGER.debug("[Landbridge Subcategories][Dialog GUI] refresh skipped; subcategory scroll is null");
            return;
        }

        if (selectedCategory == null) {
            LOGGER.debug("[Landbridge Subcategories][Dialog GUI] refresh cleared; selectedCategory is null");
            landbridgeSubcategories.clear();
            return;
        }

        List<String> subcategories = CustomNpcSubcategoryStore.getSubcategories("dialog", landbridge$categoryKey());
        if (!subcategories.contains(landbridgeSelectedSubcategory)) {
            landbridgeSelectedSubcategory = subcategories.isEmpty() ? CustomNpcSubcategoryStore.GENERAL : subcategories.get(0);
        }
        landbridgeSubcategories.setUnsortedList(subcategories);
        landbridgeSubcategories.setSelected(landbridgeSelectedSubcategory);
        LOGGER.info("[Landbridge Subcategories][Dialog GUI] REFRESH FOLDERS category={} key={} selected={} folders={} scrollList={} visible={} registered={}",
                selectedCategory.title + "#" + selectedCategory.id,
                landbridge$categoryKey(),
                landbridgeSelectedSubcategory,
                subcategories,
                landbridgeSubcategories.getList(),
                landbridgeSubcategories.visible,
                getScroll(SUB_SCROLL_ID) != null);
    }

    private void landbridge$filterDialogs() {
        if (scrollDialogs == null || selectedCategory == null) {
            LOGGER.debug("[Landbridge Subcategories][Dialog GUI] filter skipped scrollDialogs={} selectedCategory={} dialogData={}",
                    scrollDialogs != null, selectedCategory != null, dialogData != null);
            return;
        }

        landbridge$assignPendingDialogIfPresent();
        List<String> filtered = new ArrayList<>();
        List<Map.Entry<String, Dialog>> entries = landbridge$dialogEntries();
        List<String> decisions = new ArrayList<>();
        for (Map.Entry<String, Dialog> entry : entries) {
            String itemFolder = CustomNpcSubcategoryStore.getItemSubcategory("dialog", landbridge$categoryKey(), entry.getValue().id);
            decisions.add(entry.getKey() + "#" + entry.getValue().id + " -> " + itemFolder);
            if (landbridgeSelectedSubcategory.equals(itemFolder)) {
                filtered.add(entry.getKey());
            }
        }
        scrollDialogs.setList(filtered);
        if (selectedDialog != null && filtered.contains(selectedDialog.title)) {
            scrollDialogs.setSelected(selectedDialog.title);
        } else {
            landbridge$clearDialogSelectionOnly();
        }
        LOGGER.info("[Landbridge Subcategories][Dialog GUI] FILTER category={} key={} selectedFolder={} sourceCount={} decisions={} resultCount={} resultNames={} selectedDialogAfter={}",
                selectedCategory.title + "#" + selectedCategory.id,
                landbridge$categoryKey(),
                landbridgeSelectedSubcategory,
                entries.size(),
                decisions,
                filtered.size(),
                filtered,
                selectedDialog != null ? selectedDialog.title + "#" + selectedDialog.id : "<none>");
    }

    private void landbridge$clearDialogSelectionOnly() {
        selectedDialog = null;
        if (scrollDialogs != null) {
            scrollDialogs.setSelected(NO_DIALOG_SELECTION);
        }
    }

    private void landbridge$addSubcategoryButtons() {
        if (landbridgeSubcategories == null) {
            LOGGER.debug("[Landbridge Subcategories][Dialog GUI] addSubcategoryButtons skipped existingOrMissingScroll={}",
                    true);
            return;
        }

        if (getButton(SUB_EDIT_ID) == null) {
            addButton(new GuiButtonNop((IGuiInterface) (Object) this, SUB_EDIT_ID, guiLeft + 356, guiTop + 88, 56, 15, "Edit"));
            addButton(new GuiButtonNop((IGuiInterface) (Object) this, SUB_REMOVE_ID, guiLeft + 356, guiTop + 105, 56, 15, "Remove"));
            addButton(new GuiButtonNop((IGuiInterface) (Object) this, SUB_ADD_ID, guiLeft + 356, guiTop + 122, 56, 15, "Add"));
            LOGGER.info("[Landbridge Subcategories][Dialog GUI] created folder buttons");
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
        List<String> folders = CustomNpcSubcategoryStore.getSubcategories("dialog", landbridge$categoryKey());
        return folders.isEmpty() ? CustomNpcSubcategoryStore.GENERAL : folders.get(0);
    }

    private boolean landbridge$isSelectedDialogVisible() {
        return selectedDialog != null
                && selectedCategory != null
                && selectedDialog.category == selectedCategory
                && landbridgeSelectedSubcategory.equals(CustomNpcSubcategoryStore.getItemSubcategory(
                        "dialog",
                        landbridge$categoryKey(),
                        selectedDialog.id));
    }

    private boolean landbridge$categoryKeyExists(String categoryKey) {
        if (categoryKey == null || categoryData == null) {
            return false;
        }

        for (DialogCategory category : categoryData.values()) {
            if ((category.id + ":" + category.title).equals(categoryKey)) {
                return true;
            }
        }
        return false;
    }

    private void landbridge$retainExistingCategories() {
        if (categoryData == null || categoryData.isEmpty()) {
            return;
        }

        Set<String> activeKeys = new LinkedHashSet<>();
        for (DialogCategory category : categoryData.values()) {
            activeKeys.add(category.id + ":" + category.title);
        }
        LOGGER.info("[Landbridge Subcategories][Dialog GUI] retain skipped on init; activeKeys={} store is changed only on explicit category remove",
                activeKeys);
    }

    private void landbridge$assignPendingDialogIfPresent() {
        if (landbridgePendingDialogTitle == null
                || landbridgePendingDialogCategoryKey == null
                || landbridgePendingDialogSubcategory == null
                || selectedCategory == null
                || !landbridgePendingDialogCategoryKey.equals(landbridge$categoryKey())) {
            return;
        }

        for (Dialog dialog : landbridge$allKnownDialogs()) {
            if (dialog.title.equals(landbridgePendingDialogTitle)
                    || dialog.title.startsWith(landbridgePendingDialogTitle)) {
                CustomNpcSubcategoryStore.assignItem(
                        "dialog",
                        landbridgePendingDialogCategoryKey,
                        dialog.id,
                        landbridgePendingDialogSubcategory);
                LOGGER.info("[Landbridge Subcategories][Dialog GUI] assigned pending dialog {}#{} to folder={}",
                        dialog.title, dialog.id, landbridgePendingDialogSubcategory);
                landbridgePendingDialogTitle = null;
                landbridgePendingDialogCategoryKey = null;
                landbridgePendingDialogSubcategory = null;
                return;
            }
        }
        LOGGER.info("[Landbridge Subcategories][Dialog GUI] pending dialog not found yet title={} categoryKey={} folder={}",
                landbridgePendingDialogTitle,
                landbridgePendingDialogCategoryKey,
                landbridgePendingDialogSubcategory);
    }

    private List<Map.Entry<String, Dialog>> landbridge$dialogEntries() {
        Map<String, Dialog> source = new LinkedHashMap<>();

        if (selectedCategory != null && selectedCategory.dialogs != null) {
            for (Dialog dialog : selectedCategory.dialogs.values()) {
                if (dialog != null) {
                    source.put(dialog.title, dialog);
                }
            }
        }

        if (dialogData != null) {
            for (Dialog dialog : dialogData.values()) {
                if (landbridge$belongsToSelectedCategory(dialog) || landbridge$hasStoredCategoryAssignment(dialog)) {
                    source.putIfAbsent(dialog.title, dialog);
                }
            }
        }

        if (DialogController.instance != null && DialogController.instance.dialogs != null) {
            for (Dialog dialog : DialogController.instance.dialogs.values()) {
                if (landbridge$belongsToSelectedCategory(dialog) || landbridge$hasStoredCategoryAssignment(dialog)) {
                    source.putIfAbsent(dialog.title, dialog);
                }
            }
        }

        List<Map.Entry<String, Dialog>> entries = new ArrayList<>(source.entrySet());
        entries.sort(Map.Entry.comparingByKey(String.CASE_INSENSITIVE_ORDER));
        LOGGER.info("[Landbridge Subcategories][Dialog GUI] SOURCE category={} key={} selectedCategoryDialogs={} dialogData={} controllerCount={} source={}",
                selectedCategory != null ? selectedCategory.title + "#" + selectedCategory.id : "<none>",
                landbridge$categoryKey(),
                selectedCategory != null && selectedCategory.dialogs != null ? selectedCategory.dialogs.values().stream().map(dialog -> dialog.title + "#" + dialog.id).toList() : "<null>",
                dialogData != null ? dialogData.values().stream().map(dialog -> dialog.title + "#" + dialog.id + " cat=" + (dialog.category != null ? dialog.category.title + "#" + dialog.category.id : "<none>")).toList() : "<null>",
                DialogController.instance != null && DialogController.instance.dialogs != null ? DialogController.instance.dialogs.size() : -1,
                entries.stream().map(entry -> entry.getKey() + "#" + entry.getValue().id).toList());
        return entries;
    }

    private boolean landbridge$belongsToSelectedCategory(Dialog dialog) {
        if (dialog == null || selectedCategory == null || dialog.category == null) {
            return false;
        }
        return dialog.category == selectedCategory || dialog.category.id == selectedCategory.id;
    }

    private boolean landbridge$hasStoredCategoryAssignment(Dialog dialog) {
        return dialog != null
                && selectedCategory != null
                && CustomNpcSubcategoryStore.hasItemAssignment("dialog", landbridge$categoryKey(), dialog.id);
    }

    private List<Dialog> landbridge$allKnownDialogs() {
        Map<Integer, Dialog> source = new LinkedHashMap<>();

        if (selectedCategory != null && selectedCategory.dialogs != null) {
            for (Dialog dialog : selectedCategory.dialogs.values()) {
                if (dialog != null) {
                    source.put(dialog.id, dialog);
                }
            }
        }

        if (dialogData != null) {
            for (Dialog dialog : dialogData.values()) {
                if (dialog != null) {
                    source.putIfAbsent(dialog.id, dialog);
                }
            }
        }

        if (DialogController.instance != null && DialogController.instance.dialogs != null) {
            for (Dialog dialog : DialogController.instance.dialogs.values()) {
                if (dialog != null) {
                    source.putIfAbsent(dialog.id, dialog);
                }
            }
        }

        return new ArrayList<>(source.values());
    }
}
