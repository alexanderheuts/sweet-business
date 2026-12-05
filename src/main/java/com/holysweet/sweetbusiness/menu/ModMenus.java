package com.holysweet.sweetbusiness.menu;

import com.holysweet.sweetbusiness.SweetBusiness;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModMenus {

    public static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, SweetBusiness.MODID);
    public static final DeferredHolder<MenuType<?>, MenuType<TerminalMenu>> CONTRACT_TERMINAL =
            MENUS.register("contract_terminal", () -> IMenuTypeExtension.create(TerminalMenu::new));

    private ModMenus() {}
}
