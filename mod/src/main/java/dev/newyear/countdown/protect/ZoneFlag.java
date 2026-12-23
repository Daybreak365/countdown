package dev.newyear.countdown.protect;

import java.util.Locale;

/** 보호 구역에서 따로 허용하거나 막을 수 있는 일들. 기본값은 스폰에 맞춘 것이다. */
public enum ZoneFlag {
    /** 블록 부수기. 막으면 좌클릭 자체가 듣지 않는다. */
    BREAK(false),
    /** 블록·물·불 놓기, 괭이·도끼 같은 도구로 블록 바꾸기. */
    PLACE(false),
    /** 사람이 하지 않은 변화: 폭발, 불, 물, 눈, 성장, 피스톤, 떨어지는 블록, 몹, 소원. */
    CHANGE(false),
    /** 몹이 저절로 생기는 것: 자연 스폰, 스포너, 습격·순찰. 알·명령·번식·소원으로 부른 몹은 막지 않는다. */
    MOBS(false),
    DOORS(true),
    BUTTONS(true),
    CONTAINERS(false),
    /** 조명을 켜고 끄거나 색·밝기·방식을 바꾸기. */
    LIGHTS(false),
    SEATS(true),
    /** 이 모드의 놀이·상점·술자리·보신각·사진 부스. */
    GAMES(true),
    /** 작업대처럼 화면만 열고 블록은 그대로인 것. */
    STATIONS(true),
    /** 조명이 아닌 꾸미기 블록의 설정 바꾸기. */
    DECOR(false),
    /** 표지판·소리 블록·케이크처럼 블록이 달라지는 그 밖의 우클릭. */
    OTHER(false),
    /** 액자·그림·갑옷 거치대. */
    ENTITIES(false);

    public final boolean def;

    ZoneFlag(boolean def) {
        this.def = def;
    }

    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static ZoneFlag of(String key) {
        for (ZoneFlag f : values()) if (f.key().equals(key)) return f;
        return null;
    }
}
