package com.example.examplemod.mixin;

import java.util.HashMap;
import java.util.List;

import org.slf4j.Logger;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.example.examplemod.CustomNpcSubcategoryStore;
import com.mojang.logging.LogUtils;

import noppes.npcs.api.gui.IScroll;
import noppes.npcs.api.gui.ICustomGuiComponent;
import noppes.npcs.api.gui.subgui.SelectorGui;
import noppes.npcs.api.wrapper.gui.CustomGuiWrapper;
import noppes.npcs.controllers.data.Dialog;
import noppes.npcs.controllers.data.DialogCategory;

@Mixin(targets = "noppes.npcs.api.gui.subgui.SelectorGui$DialogSelectorGui", remap = false)
public abstract class DialogSelectorGuiMixin {
    @Unique private static final Logger landbridge$LOGGER = LogUtils.getLogger();
    @Unique private static final int LANDRIDGE_SUBCATEGORY_SCROLL = 9440;

    @Shadow private Dialog dialog;
    @Shadow private DialogCategory category;
    @Shadow private HashMap<String, Dialog> data;
    @Shadow private IScroll dialogScroll;

    @Unique private IScroll landbridge$subcategoryScroll;
    @Unique private String landbridge$selectedSubcategory = CustomNpcSubcategoryStore.GENERAL;

    @Inject(method = "<init>", at = @At("TAIL"))
    private void landbridge$initSelector(CustomGuiWrapper gui, int dialogId, SelectorGui.SelectionCallback callback, CallbackInfo ci) {
        landbridge$LOGGER.info("[Landbridge Subcategories][Dialog Selector] INIT dialogId={} category={} key={} dataNames={} selectedFolder={}",
                dialogId,
                category != null ? category.title + "#" + category.id : "<none>",
                landbridge$categoryKey(),
                data != null ? data.values().stream().map(dialog -> dialog.title + "#" + dialog.id + " cat=" + (dialog.category != null ? dialog.category.title + "#" + dialog.category.id : "<none>")).toList() : "<null>",
                landbridge$selectedSubcategory);

        gui.setSize(536, 226);
        if (gui.getBackgroundRect() != null) {
            gui.getBackgroundRect().setSize(536, 226);
            gui.getBackgroundRect().setTextureMaxSize(536, 226);
        }
        landbridge$layoutSelector(gui);
        gui.addLabel(9401, "Subcategories", 180, 4, 10, 8);
        landbridge$subcategoryScroll = gui.addScroll(
                LANDRIDGE_SUBCATEGORY_SCROLL,
                180,
                14,
                170,
                208,
                new String[0]
        ).setOnClick((clickedGui, scroll) -> {
            String[] selected = scroll.getSelectionList();
            if (selected.length > 0 && selected[0] != null && !selected[0].isBlank()) {
                landbridge$selectedSubcategory = selected[0];
            }

            landbridge$LOGGER.info("[Landbridge Subcategories][Dialog Selector] subcategory clicked selected={}",
                    landbridge$selectedSubcategory);
            landbridge$filterDialogScroll();
            clickedGui.update();
        });

        if (dialogScroll != null) {
            dialogScroll.setPos(355, 14).setSize(170, 208);
            landbridge$LOGGER.info("[Landbridge Subcategories][Dialog Selector] moved dialogScroll to x=355 y=14 w=170 h=208");
        }

        landbridge$refreshSubcategories();
        landbridge$filterDialogScroll();
        landbridge$logComponents(gui);
    }

    @Inject(method = "fill", at = @At("TAIL"))
    private void landbridge$afterFill(CallbackInfo ci) {
        landbridge$LOGGER.info("[Landbridge Subcategories][Dialog Selector] FILL category={} key={} dataCount={} dataNames={} selectedFolder={}",
                category != null ? category.title + "#" + category.id : "<none>",
                landbridge$categoryKey(),
                data != null ? data.size() : -1,
                data != null ? data.values().stream().map(dialog -> dialog.title + "#" + dialog.id + " cat=" + (dialog.category != null ? dialog.category.title + "#" + dialog.category.id : "<none>")).toList() : "<null>",
                landbridge$selectedSubcategory);
        landbridge$refreshSubcategories();
        landbridge$filterDialogScroll();
    }

    @Unique
    private void landbridge$refreshSubcategories() {
        if (landbridge$subcategoryScroll == null || category == null) {
            landbridge$LOGGER.info("[Landbridge Subcategories][Dialog Selector] refresh skipped scroll={} category={}",
                    landbridge$subcategoryScroll != null, category != null);
            return;
        }

        String[] subcategories = CustomNpcSubcategoryStore.getSubcategories("dialog", landbridge$categoryKey()).toArray(new String[0]);
        if (subcategories.length > 0 && java.util.Arrays.stream(subcategories).noneMatch(landbridge$selectedSubcategory::equals)) {
            landbridge$selectedSubcategory = subcategories[0];
        }
        landbridge$subcategoryScroll.setList(subcategories);
        landbridge$subcategoryScroll.setSelectionList(landbridge$selectedSubcategory);
        landbridge$LOGGER.info("[Landbridge Subcategories][Dialog Selector] REFRESH FOLDERS category={} key={} selected={} folders={}",
                category.title + "#" + category.id,
                landbridge$categoryKey(),
                landbridge$selectedSubcategory,
                java.util.Arrays.toString(subcategories));
    }

    @Unique
    private void landbridge$filterDialogScroll() {
        if (dialogScroll == null || data == null) {
            landbridge$LOGGER.warn("[Landbridge Subcategories][Dialog Selector] filter skipped dialogScroll={} data={}",
                    dialogScroll != null, data != null);
            return;
        }

        java.util.List<String> decisions = new java.util.ArrayList<>();
        String[] filtered = data.values().stream()
                .filter(dialog -> {
                    String itemFolder = CustomNpcSubcategoryStore.getItemSubcategory("dialog", landbridge$categoryKey(), dialog.id);
                    decisions.add(dialog.title + "#" + dialog.id + " -> " + itemFolder);
                    return landbridge$selectedSubcategory.equals(itemFolder);
                })
                .map(Dialog::getName)
                .toArray(String[]::new);

        dialogScroll.setList(filtered);
        landbridge$LOGGER.info("[Landbridge Subcategories][Dialog Selector] FILTER category={} key={} selectedFolder={} decisions={} count={} result={}",
                category != null ? category.title + "#" + category.id : "<none>",
                landbridge$categoryKey(),
                landbridge$selectedSubcategory,
                decisions,
                filtered.length,
                java.util.Arrays.toString(filtered));
    }

    @Unique
    private void landbridge$layoutSelector(CustomGuiWrapper gui) {
        ICustomGuiComponent categoryLabel = gui.getComponent(0);
        if (categoryLabel != null) {
            categoryLabel.setPos(8, 4);
        }

        ICustomGuiComponent dialogLabel = gui.getComponent(1);
        if (dialogLabel != null) {
            dialogLabel.setPos(355, 4);
        }

        ICustomGuiComponent categoryScroll = gui.getComponent(2);
        if (categoryScroll != null) {
            categoryScroll.setPos(4, 14).setSize(170, 208);
        }

        landbridge$LOGGER.info("[Landbridge Subcategories][Dialog Selector] layout applied categoryLabel={} categoryScroll={} dialogLabel={} dialogScroll={}",
                categoryLabel != null,
                categoryScroll != null,
                dialogLabel != null,
                dialogScroll != null);
    }

    @Unique
    private String landbridge$categoryKey() {
        if (category == null) {
            return "<none>";
        }
        return category.id + ":" + category.title;
    }

    @Unique
    private void landbridge$logComponents(CustomGuiWrapper gui) {
        List<ICustomGuiComponent> components = gui.getComponents();
        landbridge$LOGGER.info("[Landbridge Subcategories][Dialog Selector] components count={} guiSize={}x{}",
                components.size(), gui.getWidth(), gui.getHeight());
        for (ICustomGuiComponent component : components) {
            landbridge$LOGGER.info("[Landbridge Subcategories][Dialog Selector] component id={} type={} x={} y={} w={} h={} visible={}",
                    component.getID(),
                    component.getType(),
                    component.getPosX(),
                    component.getPosY(),
                    component.getWidth(),
                    component.getHeight(),
                    component.getVisible());
        }
    }
}
