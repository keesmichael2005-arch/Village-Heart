package dev.villageheart.client.mixin;

import java.util.Map;
import net.minecraft.client.model.geom.ModelPart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** #162: the parts of a model a resource pack made, to find its mouth and brow by name. */
@Mixin(ModelPart.class)
public interface ModelPartChildren {
	@Accessor("children")
	Map<String, ModelPart> villageheart$children();
}
