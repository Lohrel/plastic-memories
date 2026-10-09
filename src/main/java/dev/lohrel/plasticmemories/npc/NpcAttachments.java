package dev.lohrel.plasticmemories.npc;

import dev.lohrel.plasticmemories.PlasticMemories;
import java.util.function.Supplier;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.ListTag;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.attachment.IAttachmentHolder;
import net.neoforged.neoforge.attachment.IAttachmentSerializer;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/** What any NPC carries with it as data, ours or another mod's: saved with the entity by NeoForge. */
public final class NpcAttachments {
    private static final DeferredRegister<AttachmentType<?>> TYPES =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, PlasticMemories.MOD_ID);

    /** What she holds for whom (ADR 027 §2). */
    public static final Supplier<AttachmentType<HeldFor>> HELD_FOR = TYPES.register("held_for",
            () -> AttachmentType.builder(HeldFor::new).serialize(new IAttachmentSerializer<ListTag, HeldFor>() {
                @Override
                public HeldFor read(IAttachmentHolder holder, ListTag tag, HolderLookup.Provider registries) {
                    return HeldFor.load(tag, registries);
                }

                @Override
                public ListTag write(HeldFor held, HolderLookup.Provider registries) {
                    return held.save(registries);
                }
            }).build());

    private NpcAttachments() {
    }

    public static void register(IEventBus modBus) {
        TYPES.register(modBus);
    }
}
