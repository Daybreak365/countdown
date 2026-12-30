package dev.newyear.countdown.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.newyear.countdown.SyncPayload;
import dev.newyear.countdown.bell.BellPackets;
import dev.newyear.countdown.bell.BellUsers;
import dev.newyear.countdown.bell.BosingakBellBlockEntity;
import dev.newyear.countdown.bell.ModBlocks;
import dev.newyear.countdown.omikuji.OmikujiBlockEntity;
import dev.newyear.countdown.omikuji.OmikujiBlocks;
import dev.newyear.countdown.omikuji.OmikujiPackets;
import dev.newyear.countdown.wish.WishEntities;
import dev.newyear.countdown.wish.WishPackets;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import dev.newyear.countdown.ModReg;

public class NewYearCountdownClient implements ClientModInitializer {
    private static final KeyMapping.Category CATEGORY = KeyMapping.Category.register(ModReg.id("main"));
    private static KeyMapping openSettings;
    private static KeyMapping openWishes;
    private static KeyMapping sebae;
    private static KeyMapping replay;
    private static KeyMapping wishChat;
    private static KeyMapping wishHud;
    private static KeyMapping wishAdmin;

    @Override
    public void onInitializeClient() {
        DiscordMediaClient.register();
        ClientTickEvents.END_CLIENT_TICK.register(client -> DiscordMediaClient.tick());
        ClientPlayNetworking.registerGlobalReceiver(dev.newyear.countdown.discord.DisplayNamePackets.OpenS2C.ID,
                (payload, context) -> context.client().gui.setScreen(new DisplayNameScreen(payload)));
        ClientPlayNetworking.registerGlobalReceiver(dev.newyear.countdown.discord.DisplayNamePackets.ResultS2C.ID,
                (payload, context) -> {
                    if (context.client().gui.screen() instanceof DisplayNameScreen screen) screen.result(payload);
                });
        // 디스코드 연동 화면: 접속 중(설정 단계)에도, 게임 안에서도 같은 화면을 쓴다.
        net.fabricmc.fabric.api.client.networking.v1.ClientConfigurationNetworking.registerGlobalReceiver(
                dev.newyear.countdown.discord.DiscordLinkPackets.PromptS2C.ID,
                (payload, context) -> context.client().execute(() -> DiscordLinkClient.onPrompt(context.client(), true, payload,
                        () -> context.responseSender().disconnect(net.minecraft.network.chat.Component.literal("디스코드 연동 시간이 지났습니다. 다시 접속해 주세요.")))));
        net.fabricmc.fabric.api.client.networking.v1.ClientConfigurationNetworking.registerGlobalReceiver(
                dev.newyear.countdown.discord.DiscordLinkPackets.DoneS2C.ID,
                (payload, context) -> context.client().execute(() -> DiscordLinkClient.onDone(context.client(), payload)));
        DiscordLinkClient.registerSocial();
        ClientPlayNetworking.registerGlobalReceiver(dev.newyear.countdown.discord.DiscordLinkPackets.PromptS2C.ID,
                (payload, context) -> DiscordLinkClient.onPrompt(context.client(), false, payload, null));
        ClientPlayNetworking.registerGlobalReceiver(dev.newyear.countdown.discord.DiscordLinkPackets.DoneS2C.ID,
                (payload, context) -> DiscordLinkClient.onDone(context.client(), payload));
        dev.newyear.countdown.client.ai.RuntimeHud.register();
        ClientConfig.load();

        ClientPlayNetworking.registerGlobalReceiver(SyncPayload.ID, (payload, context) -> ClientCountdown.onSync(payload));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            DiscordMediaClient.clear();
            ClientCountdown.reset();
            BellSession.stop(client, false);
            BellCamera.reset();
            BellUsers.clear();
            OmikujiBook.clear();
            OmikujiHud.sync();
            WishBook.clear();
            SebaePose.clear();
            BlackoutPose.clear();
            NewspaperSeat.clear();
            PhotoBoothSession.reset();
            PhotoPose.clear();
            JjanClient.clear();
            // 소원 텍스처는 GPU 자원이라 렌더 스레드에서 닫는다 (DISCONNECT 는 네트워크 스레드에서 올 수 있다)
            if (client.isSameThread()) dev.newyear.countdown.client.ai.AiClientState.clear();
            else client.execute(dev.newyear.countdown.client.ai.AiClientState::clear);
        });
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
            client.execute(() -> GraphicsLevel.suggest(client));
            DebugAccess.sendAuth();
            dev.newyear.countdown.client.ai.AiClientState.action("sync", "");
        });

        HudElementRegistry.addLast(ModReg.id("countdown"), CountdownHud::render);
        HudElementRegistry.addLast(ModReg.id("bell"), BellSession::renderHud);
        HudElementRegistry.addLast(ModReg.id("omikuji"), OmikujiHud::render);
        // AI 소원 엔진 (첫눈): 선언형 UI 연산 수신 + HUD
        HudElementRegistry.addLast(ModReg.id("wish_ai"), dev.newyear.countdown.client.ai.AiHud::render);
        HudElementRegistry.addLast(ModReg.id("replay_progress"), dev.newyear.countdown.client.replay.ReplayExport::renderHud);
        ChipGuideHud.init();
        ChipPouchWidget.init();   // 가방 창 아래의 칩 보관함
        HudElementRegistry.addLast(ModReg.id("blackout"), BlackoutPose::renderHud);   // 눈꺼풀은 다른 모든 것 위에
        ClientPlayNetworking.registerGlobalReceiver(dev.newyear.countdown.jjan.JjanBlackout.StateS2C.ID, (payload, context) -> BlackoutPose.receive(payload));
        ClientPlayNetworking.registerGlobalReceiver(dev.newyear.countdown.ai.net.AiPackets.UiS2C.ID,
                (payload, context) -> dev.newyear.countdown.client.ai.AiClientState.apply(payload.json()));

        // 오미쿠지 칸: 한 번이라도 받았다면 인벤토리 옆에 나타난다
        ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
            if (screen instanceof InventoryScreen || screen instanceof CreativeModeInventoryScreen) {
                net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> hs = (net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>) screen;
                if (OmikujiBook.size() > 0) Screens.getWidgets(screen).add(new OmikujiSlotWidget(hs));
                if (WishBook.size() > 0) Screens.getWidgets(screen).add(new WishSlotWidget(hs));
            }
        });

        // 보신각: 렌더러 + 패킷 처리
        BlockEntityRenderers.register(ModBlocks.BELL_BE, BellRenderer::new);
        BlockEntityRenderers.register(OmikujiBlocks.OMIKUJI_BE, OmikujiRenderer::new);
        BlockEntityRenderers.register(dev.newyear.countdown.gacha.GachaBlocks.GACHA_BE, GachaRenderer::new);
        BlockEntityRenderers.register(dev.newyear.countdown.gacha.Souvenirs.YUT_BE, YutBoardRenderer::new);
        YutClient.init();        // 윷판: 조준점 아래 조작 안내, 판 위 강조
        // 새해 네컷 포토부스: 렌더러, 촬영 세션, 촬영 중 입구 커튼 잠금
        BlockEntityRenderers.register(dev.newyear.countdown.photo.PhotoBooth.BOOTH_BE, PhotoBoothRenderer::new);
        dev.newyear.countdown.photo.PhotoBooth.LOCKED = entity -> entity == Minecraft.getInstance().player && PhotoBoothSession.isActive();
        ClientPlayNetworking.registerGlobalReceiver(dev.newyear.countdown.photo.PhotoBooth.OpenS2C.ID,
                (payload, context) -> PhotoBoothSession.open(context.client(), payload.pos()));
        ClientPlayNetworking.registerGlobalReceiver(dev.newyear.countdown.photo.PhotoBooth.ShootS2C.ID,
                (payload, context) -> PhotoBoothSession.onShoot(context.client(), payload));
        ClientPlayNetworking.registerGlobalReceiver(dev.newyear.countdown.photo.PhotoBooth.LookS2C.ID,
                (payload, context) -> PhotoPose.set(payload.player(), payload.pose()));
        ClientTickEvents.END_CLIENT_TICK.register(PhotoBoothSession::tick);
        dev.newyear.countdown.client.fireworks.FireworksClient.init();   // 불꽃 쇼: 받기, 그리기, 빛, 소리
        dev.newyear.countdown.client.replay.ReplayRecorder.init();       // 최근 3분 기록 (영상 만들기)
        dev.newyear.countdown.client.replay.ReplayExport.init();
        net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback.EVENT.register((d, reg) -> d.register(
                net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal("영상").executes(c -> {
                    Minecraft mc = Minecraft.getInstance();
                    mc.execute(() -> mc.gui.setScreen(new dev.newyear.countdown.client.replay.ReplayScreen()));
                    return 1;
                })));
        RouletteClient.init();   // 카지노 룰렛: 테이블 렌더러, 베팅 자리 강조, 화면 표시
        WheelClient.init();      // 카지노 돌림판(일반·복불복): 렌더러, 칸 강조, 화면 표시, 레버, 바늘 딸깍
        BlackjackClient.init();  // 카지노 블랙잭: 렌더러(테이블·카드·눈사람 딜러), 규칙 화면, 자리·버튼 강조, 화면 표시
        SlotClient.init();   // 카지노 슬롯머신: 렌더러(캐비닛·릴·전광판·잭팟 간판·레버), 화면 표시
        PokerClient.init();  // 카지노 포커: 렌더러(타원 테이블·카드·칩·눈사람 딜러), 규칙 화면, 금액 창, 내 카드, 화면 표시
        FarkleClient.init();  // 카지노 파클: 렌더러(둥근 테이블·주사위·컵·눈사람), 화면 표시
        BaccaratClient.init();   // 카지노 바카라: 렌더러(테이블·카드·전적판·눈사람 딜러), 화면 표시
        SicboClient.init();      // 카지노 다이사이: 렌더러(테이블·주사위 통·전광판·눈사람), 화면 표시
        CrapsClient.init();      // 카지노 크랩스: 렌더러(테이블·던진 주사위·포인트 표시·전광판·눈사람), 화면 표시
        CrashClient.init();      // 카지노 불꽃 크래시: 렌더러(유리 돔·마을·전광판), 돔 속 작은 불꽃, 화면 표시
        PinballClient.init();    // 카지노 핀볼: 렌더러(공·플리퍼), 손잡이를 놓는 때, 소리
        SantaHatModel.init();    // 산타 모자: 머리에 쓴 모습과 아이템
        PoolClient.init();       // 카지노 포켓볼: 렌더러, 큐를 잡은 동안의 조작과 카메라, 몸짓
        DartsClient.init();      // 카지노 다트: 렌더러, 겨누고 던지기, 1인칭 손
        BowlClient.init();       // 카지노 볼링: 렌더러, 걸어 나가 던지기, 공을 따라가는 카메라, 몸짓
        SeotdaClient.init();     // 카지노 섯다: 렌더러(화투), 내 패 받기, 화면 표시
        ChinchiroClient.init();  // 카지노 친치로: 렌더러(둥근 테이블·사발·주사위·눈사람), 화면 표시
        dev.newyear.countdown.client.fishing.FishingClient.init();   // 겨울 낚시: 낚싯대·찌·물고기 모양, 조작과 줄다리기, 어판장
        LotteryClient.init(); // 카지노 복권: 판매대 렌더러(눈사람 점원·진열장·전광판·간판), 긁는 화면, 화면 표시
        ZoneClient.init();   // 스폰 등 보호 구역: 좌클릭 막기, 구역 도구의 테두리와 창
        dev.newyear.countdown.client.decor.DecorClient.init();   // 건축·인테리어 꾸미기: 카펫·벽·마키 모델, 줄조명·네온·샹들리에·전광판 그리기, 설정 창
        JjanClient.init(CATEGORY);   // 짠: 테이블 렌더러, 스냅숏 수신, 잔 들기·메뉴 키, 좌클릭 한 모금
        ItemAnim.register();   // 캡슐/기념품 모델 상태 전환 (흔들림·열림·불꽃…)
        ClientPlayNetworking.registerGlobalReceiver(OmikujiPackets.AnimS2C.ID, (payload, context) -> {
            Minecraft mc = context.client();
            if (mc.level != null && mc.level.getBlockEntity(payload.pos()) instanceof OmikujiBlockEntity be) {
                be.animStart = mc.level.getGameTime();
                be.animResult = payload.result();
            }
        });
        ClientPlayNetworking.registerGlobalReceiver(OmikujiPackets.PileS2C.ID,
                (payload, context) -> context.client().gui.setScreen(new OmikujiPickScreen(payload.pos(), payload.layout(), payload.count())));
        ClientPlayNetworking.registerGlobalReceiver(OmikujiPackets.RummageS2C.ID, (payload, context) -> {
            Minecraft mc = context.client();
            if (mc.level != null && mc.level.getBlockEntity(payload.pos()) instanceof OmikujiBlockEntity be) {
                be.rummaging = payload.active();
                if (payload.active()) be.rummageAt = mc.level.getGameTime();
            }
            if (!payload.active() && mc.gui.screen() instanceof OmikujiPickScreen screen) screen.released(payload.pos());
        });
        ClientPlayNetworking.registerGlobalReceiver(OmikujiPackets.ResultS2C.ID, (payload, context) -> {
            OmikujiBook.Entry e = new OmikujiBook.Entry(payload.result(), payload.number(), payload.time(), payload.seed());
            int idx = OmikujiBook.add(e);               // 시간순 인덱스: 0 = 첫 뽑기, 1.. = 추가 뽑기 회차
            context.client().gui.setScreen(new OmikujiResultScreen(e, idx));
        });
        ClientPlayNetworking.registerGlobalReceiver(OmikujiPackets.BookS2C.ID, (payload, context) -> {
            java.util.List<OmikujiBook.Entry> list = new java.util.ArrayList<>();
            int n = Math.min(payload.results().size(), Math.min(payload.numbers().size(), Math.min(payload.times().size(), payload.seeds().size())));
            for (int i = 0; i < n; i++) {
                list.add(new OmikujiBook.Entry(payload.results().get(i), payload.numbers().get(i), payload.times().get(i), payload.seeds().get(i)));
            }
            OmikujiBook.replace(list);
            OmikujiHud.sync();
        });
        // 오미쿠지 관리자 콘솔 (뽑기대 뒤편 버튼)
        ClientPlayNetworking.registerGlobalReceiver(dev.newyear.countdown.omikuji.OmikujiAdmin.ListS2C.ID,
                (payload, context) -> context.client().gui.setScreen(new OmikujiAdminScreen(context.client().gui.screen() instanceof AdminToolsScreen t ? t : null, payload.users())));
        // 소원 연등
        EntityRendererRegistry.register(WishEntities.LANTERN, WishLanternRenderer::new);
        ClientPlayNetworking.registerGlobalReceiver(WishPackets.OpenS2C.ID, (payload, context) -> context.client().gui.setScreen(new WishScreen()));
        ClientPlayNetworking.registerGlobalReceiver(WishPackets.BookS2C.ID, (payload, context) -> {
            java.util.List<WishBook.Wish> list = new java.util.ArrayList<>();
            int n = Math.min(payload.texts().size(), payload.times().size());
            for (int i = 0; i < n; i++) list.add(new WishBook.Wish(payload.texts().get(i), payload.times().get(i)));
            WishBook.replace(list);
        });
        ClientPlayNetworking.registerGlobalReceiver(BellPackets.EngageS2C.ID,
                (payload, context) -> BellSession.start(context.client(), payload.pos()));
        ClientPlayNetworking.registerGlobalReceiver(BellPackets.ForceExitS2C.ID,
                (payload, context) -> BellSession.stop(context.client(), false));
        ClientPlayNetworking.registerGlobalReceiver(BellPackets.AngleS2C.ID, (payload, context) -> {
            BosingakBellBlockEntity bell = bellAt(context.client(), payload.pos());
            if (bell != null && !bell.localControlled) bell.strikerTarget = payload.angle();
        });
        ClientPlayNetworking.registerGlobalReceiver(BellPackets.RingS2C.ID, (payload, context) -> {
            BosingakBellBlockEntity bell = bellAt(context.client(), payload.pos());
            if (bell != null) bell.onRingClient(payload.strength());
        });
        LevelRenderEvents.COLLECT_SUBMITS.register(BellPreview::render);
        LevelRenderEvents.COLLECT_SUBMITS.register(dev.newyear.countdown.client.ai.BlockPreview::render);
        dev.newyear.countdown.client.ai.DynamicTextures.register();
        dev.newyear.countdown.client.ai.BuildHologram.register();
        ClientTickEvents.START_CLIENT_TICK.register(BellSession::tick);
        ClientTickEvents.END_CLIENT_TICK.register(BellSession::follow);

        // 조작(Controls)에 등록되는 키. 기본값은 미지정.
        openSettings = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.newyearcountdown.settings", InputConstants.Type.KEYBOARD, InputConstants.UNKNOWN.getValue(),
                CATEGORY));
        openWishes = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.newyearcountdown.wishes", InputConstants.Type.KEYBOARD, InputConstants.UNKNOWN.getValue(),
                CATEGORY));
        sebae = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.newyearcountdown.sebae", InputConstants.Type.KEYBOARD, InputConstants.KEY_B,
                CATEGORY));
        wishChat = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.newyearcountdown.wish_chat", InputConstants.Type.KEYBOARD, InputConstants.KEY_G,
                CATEGORY));
        wishHud = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.newyearcountdown.wish_hud", InputConstants.Type.KEYBOARD, InputConstants.KEY_J,
                CATEGORY));
        wishAdmin = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.newyearcountdown.wish_admin", InputConstants.Type.KEYBOARD, InputConstants.UNKNOWN.getValue(),
                CATEGORY));
        replay = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.newyearcountdown.replay", InputConstants.Type.KEYBOARD, InputConstants.KEY_F9,
                CATEGORY));
        PauseMenuButtons.register(replay, openSettings);   // ESC 메뉴: 하이라이트 영상 · 카운트다운 설정
        ClientPlayNetworking.registerGlobalReceiver(dev.newyear.countdown.sebae.Sebae.StateS2C.ID, (payload, context) -> {
            if (payload.bowing()) SebaePose.start(payload.player());
            else SebaePose.stop(payload.player());
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            BlackoutPose.tick(client);
            NewspaperSeat.tick(client);
            dev.newyear.countdown.client.ai.RuntimeHud.tick(client);
            CountdownTicker.tick(client);
            while (replay.consumeClick()) {
                if (client.gui.screen() == null && client.player != null) client.gui.setScreen(new dev.newyear.countdown.client.replay.ReplayScreen());
            }
            while (openWishes.consumeClick()) {
                if (WishBook.size() > 0 && client.gui.screen() == null) client.gui.setScreen(new WishBookScreen());
            }
            while (sebae.consumeClick()) {
                if (client.gui.screen() == null && client.player != null) {
                    ClientPlayNetworking.send(new dev.newyear.countdown.sebae.Sebae.StartC2S());
                }
            }
            while (wishChat.consumeClick()) {
                if (client.gui.screen() == null && client.player != null) client.gui.setScreen(new dev.newyear.countdown.client.ai.WishChatScreen());
            }
            while (wishHud.consumeClick()) {
                dev.newyear.countdown.client.ai.AiHud.collapsed = !dev.newyear.countdown.client.ai.AiHud.collapsed;
            }
            while (wishAdmin.consumeClick()) {
                // 관리자면 서버가 개요를 보내며 화면이 열린다 (권한은 서버가 판단)
                if (client.gui.screen() == null && client.player != null) dev.newyear.countdown.client.ai.AdminClient.openRequest();
            }
            dev.newyear.countdown.client.ai.AiHud.openKeyName = wishChat.getTranslatedKeyMessage().getString();
            while (openSettings.consumeClick()) {
                client.gui.setScreen(new SettingsScreen(client.gui.screen()));
            }
        });
    }

    private static BosingakBellBlockEntity bellAt(Minecraft mc, BlockPos pos) {
        if (mc.level == null) return null;
        BlockEntity be = mc.level.getBlockEntity(pos);
        return be instanceof BosingakBellBlockEntity b ? b : null;
    }
}
