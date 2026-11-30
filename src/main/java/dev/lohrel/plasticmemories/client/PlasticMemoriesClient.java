package dev.lohrel.plasticmemories.client;

import com.mojang.brigadier.arguments.StringArgumentType;
import dev.lohrel.plasticmemories.PlasticMemories;
import dev.lohrel.plasticmemories.conversation.OutgoingChatRoute;
import dev.lohrel.plasticmemories.skill.SkillId;
import java.util.Locale;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientChatEvent;
import dev.lohrel.plasticmemories.client.parts.DrawnParts;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import com.mojang.blaze3d.platform.InputConstants;
import dev.lohrel.plasticmemories.client.voice.VoiceFiles;
import dev.lohrel.plasticmemories.client.voice.VoiceHelperProcess;
import dev.lohrel.plasticmemories.client.voice.VoiceHud;
import dev.lohrel.plasticmemories.client.voice.VoiceInput;
import dev.lohrel.plasticmemories.client.voice.VoiceSettingsScreen;
import dev.lohrel.plasticmemories.client.voice.VoiceSettingsStore;
import java.nio.file.Path;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import org.lwjgl.glfw.GLFW;

/** Client entry point: registers the /plasticmemories command and redirects chat during a private conversation. */
@Mod(value = PlasticMemories.MOD_ID, dist = Dist.CLIENT)
@EventBusSubscriber(modid = PlasticMemories.MOD_ID, value = Dist.CLIENT)
public final class PlasticMemoriesClient {
    private static final ConversationOrchestrator ORCHESTRATOR = new ConversationOrchestrator();
    /** Hold to speak to her (ADR 030). B is free in vanilla; players can rebind it under Controls. */
    private static final KeyMapping PUSH_TO_TALK = new KeyMapping("key.plastic_memories.push_to_talk",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_B, "key.categories.plastic_memories");
    /** Made on first use, when the saved choice can be read; nothing loads until it is turned on. */
    private static VoiceInput voice;

    public PlasticMemoriesClient(ModContainer container) {
        // The Mods list's Config button.
        container.registerExtensionPoint(IConfigScreenFactory.class, (mod, parent) -> settingsScreen(parent));
    }

    static Screen settingsScreen(Screen parent) {
        return new PlasticMemoriesSettingsScreen(parent, ORCHESTRATOR::providerSettingsScreen,
                PlasticMemoriesClient::voiceSettingsScreen);
    }

    static Screen voiceSettingsScreen(Screen parent) {
        return new VoiceSettingsScreen(parent, voice(), voiceSettingsStore(), voiceFiles(), PUSH_TO_TALK);
    }

    static VoiceInput voice() {
        if (voice == null) {
            VoiceFiles files = voiceFiles();
            voice = new VoiceInput(
                    () -> VoiceHelperProcess.start(files,
                            () -> PlasticMemoriesClient.class.getResourceAsStream(VoiceHelperProcess.RESOURCE)),
                    new VoiceInput.Output() {
                        @Override
                        public void deliver(String text) {
                            ORCHESTRATOR.sendPrivateMessage(text);
                        }

                        @Override
                        public boolean busy() {
                            return ORCHESTRATOR.requestPending();
                        }

                        @Override
                        public void notice(String message) {
                            ConversationOrchestrator.showLocal(Component.literal("[Plastic Memories] " + message));
                        }
                    },
                    voiceSettingsStore().load());
        }
        return voice;
    }

    private static Path voiceFolder() {
        return FMLPaths.CONFIGDIR.get().resolve(PlasticMemories.MOD_ID);
    }

    private static VoiceSettingsStore voiceSettingsStore() {
        return new VoiceSettingsStore(voiceFolder().resolve("voice.json"));
    }

    private static VoiceFiles voiceFiles() {
        return new VoiceFiles(voiceFolder().resolve("voice"));
    }

    @SubscribeEvent
    static void registerKeys(RegisterKeyMappingsEvent event) {
        event.register(PUSH_TO_TALK);
    }

    @SubscribeEvent
    static void registerVoiceHud(RegisterGuiLayersEvent event) {
        event.registerAboveAll(ResourceLocation.fromNamespaceAndPath(PlasticMemories.MOD_ID, "voice"),
                new VoiceHud(PlasticMemoriesClient::voice));
    }

    @SubscribeEvent
    static void listen(net.neoforged.neoforge.client.event.ClientTickEvent.Post event) {
        // isDown is false while any screen is open, chat included, so typing a B never records.
        voice().tick(ORCHESTRATOR.conversation().target().map(target -> target.npcId()).orElse(null),
                PUSH_TO_TALK.isDown());
    }

    private static int openVoiceSettings() {
        Minecraft.getInstance().setScreen(voiceSettingsScreen(null));
        return 1;
    }

    /** Her inventory screen (ADR 027 §1). */
    @SubscribeEvent
    static void registerScreens(net.neoforged.neoforge.client.event.RegisterMenuScreensEvent event) {
        event.register(dev.lohrel.plasticmemories.inventory.NpcMenus.NPC_INVENTORY.get(), NpcInventoryScreen::new);
    }

    // Registered client-side so the command (and the NPC name in it) is never sent to the server. See ADR 004.
    @SubscribeEvent
    static void registerClientCommands(RegisterClientCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("plasticmemories")
                .executes(context -> ORCHESTRATOR.showHelp())
                .then(Commands.literal("help").executes(context -> ORCHESTRATOR.showHelp()))
                .then(Commands.literal("status").executes(context -> ORCHESTRATOR.showStatus()))
                .then(Commands.literal("leave").executes(context -> ORCHESTRATOR.leave()))
                .then(Commands.literal("cook").executes(context -> ORCHESTRATOR.requestCook()))
                .then(Commands.literal("food").executes(context -> ORCHESTRATOR.requestFood()))
                .then(Commands.literal("stop").executes(context -> ORCHESTRATOR.requestStop()))
                .then(Commands.literal("debug").executes(context -> ORCHESTRATOR.toggleDeveloperMode()))
                .then(Commands.literal("record").executes(context -> ORCHESTRATOR.toggleRecording()))
                .then(Commands.literal("appearance").executes(context -> ORCHESTRATOR.openAppearance()))
                // Straight to the server, past the engine: for trying a behaviour out on its own.
                .then(Commands.literal("do")
                        .then(Commands.argument("skill", StringArgumentType.word())
                                .suggests((context, builder) -> SharedSuggestionProvider.suggest(
                                        SkillId.implemented().stream()
                                                .map(skill -> skill.name().toLowerCase(Locale.ROOT)),
                                        builder))
                                .executes(context -> ORCHESTRATOR.requestSkill(
                                        StringArgumentType.getString(context, "skill")))
                                .then(Commands.argument("words", StringArgumentType.greedyString())
                                        .executes(context -> ORCHESTRATOR.requestSkill(
                                                StringArgumentType.getString(context, "skill"),
                                                StringArgumentType.getString(context, "words"))))))
                .then(Commands.literal("character").executes(context -> ORCHESTRATOR.openCharacterProfile()))
                .then(Commands.literal("provider").executes(context -> ORCHESTRATOR.openProviderSettings()))
                .then(Commands.literal("voice").executes(context -> openVoiceSettings()))
                .then(Commands.literal("memory")
                        .then(Commands.literal("status").executes(context -> ORCHESTRATOR.showMemoryStatus()))
                        .then(Commands.literal("clear").executes(context -> ORCHESTRATOR.clearMemory())))
                .then(Commands.literal("decision")
                        .executes(context -> ORCHESTRATOR.showDecisionStatus())
                        .then(Commands.argument("message", StringArgumentType.greedyString())
                                .executes(context -> ORCHESTRATOR.showDecisionFor(
                                        StringArgumentType.getString(context, "message")))))
                .then(Commands.literal("lorebook").executes(context -> ORCHESTRATOR.openLorebookLibrary()))
                .then(Commands.literal("persona")
                        .executes(context -> ORCHESTRATOR.openPersonas())
                        .then(Commands.literal("next").executes(context -> ORCHESTRATOR.nextPersona())))
                .then(Commands.argument("npc", StringArgumentType.string())
                        .executes(context -> ORCHESTRATOR.enter(
                                StringArgumentType.getString(context, "npc")))));
    }

    @SubscribeEvent
    static void interceptPrivateChat(ClientChatEvent event) {
        if (ORCHESTRATOR.conversation().route(event.getOriginalMessage()) != OutgoingChatRoute.LOCAL_PRIVATE) {
            return;
        }
        // Cancel before it's sent: the message must never reach server chat.
        event.setCanceled(true);
        ORCHESTRATOR.sendPrivateMessage(event.getOriginalMessage());
    }

    /** Only the client knows which NPC the player is talking to, so it decides what to react to. */
    @SubscribeEvent
    static void reactToDanger(net.neoforged.neoforge.client.event.ClientTickEvent.Post event) {
        for (var alarm : dev.lohrel.plasticmemories.network.NpcDangerInbox.drain()) {
            ORCHESTRATOR.reactToDanger(alarm.npcId(), alarm.attacker());
        }
        // A moment she speaks up about, told by the server to her owner (ADR 036 §2).
        for (var moment : dev.lohrel.plasticmemories.network.NpcMomentInbox.drain()) {
            ORCHESTRATOR.speakUp(moment);
        }
    }

    @SubscribeEvent
    static void prepareOnJoin(ClientPlayerNetworkEvent.LoggingIn event) {
        ORCHESTRATOR.prepareDecisions();
        voice().joinedWorld();
    }

    @SubscribeEvent
    static void clearConversationOnDisconnect(ClientPlayerNetworkEvent.LoggingOut event) {
        dev.lohrel.plasticmemories.network.NpcDangerInbox.clear();
        dev.lohrel.plasticmemories.network.NpcMomentInbox.clear();
        DrawnParts.forgetAsked();
        dev.lohrel.plasticmemories.network.SkillAftermath.clear();
        ORCHESTRATOR.clearOnDisconnect();
    }
}
