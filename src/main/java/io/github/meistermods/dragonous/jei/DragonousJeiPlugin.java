package io.github.meistermods.dragonous.jei;

import io.github.meistermods.dragonous.Dragonous;
import io.github.meistermods.dragonous.item.ModItems;
import java.util.ArrayList;
import java.util.List;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.recipe.vanilla.IJeiIngredientInfoRecipe;
import mezz.jei.api.registration.IRecipeRegistration;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.resources.ResourceLocation;

@JeiPlugin
public final class DragonousJeiPlugin implements IModPlugin {
  private static final ResourceLocation ID =
      ResourceLocation.fromNamespaceAndPath(Dragonous.MOD_ID, "jei_plugin");

  @Override
  public ResourceLocation getPluginUid() {
    return ID;
  }

  @Override
  public void registerRecipes(IRecipeRegistration registration) {
    var pages = new ArrayList<IJeiIngredientInfoRecipe>();
    for (var entry : ModItems.entries()) {
      var item = entry.get();
      String key = item.getDescriptionId() + ".jei";
      if (I18n.exists(key)) {
        registration
            .getIngredientManager()
            .createTypedIngredient(VanillaTypes.ITEM_STACK, item.getDefaultInstance())
            .ifPresent(ingredient -> pages.add(new ItemInfo(ingredient, key)));
      }
    }
    registration.addRecipes(RecipeTypes.INFORMATION, pages);
  }

  // JEI 15's addIngredientInfo resolves translations at registration, before later language
  // changes.
  private record ItemInfo(ITypedIngredient<?> ingredient, String translationKey)
      implements IJeiIngredientInfoRecipe {
    @Override
    public List<ITypedIngredient<?>> getIngredients() {
      return List.of(ingredient);
    }

    @Override
    public List<FormattedText> getDescription() {
      return List.of(Component.translatable(translationKey));
    }
  }
}
