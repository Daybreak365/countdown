package dev.newyear.countdown.fireworks;

/**
 * 엔진 확인용 견본 대본들. 연출이 아니라 종류·옵션을 하나씩 보여 주는 시험 도구다.
 * /fireworks show catalog, /fireworks show stress 로 쓴다.
 */
public final class FireworksCatalog {
    private FireworksCatalog() {}

    /** 모든 종류를 4.5초 간격으로 한 발씩. */
    public static String catalog() {
        StringBuilder b = new StringBuilder("{\"name\":\"catalog\",\"wind\":[1.2,0],\"cues\":[\n");
        String[] cues = {
                "\"type\":\"peony\",\"color\":\"red\"",
                "\"type\":\"peony\",\"color\":\"blue\",\"pistil\":\"white\"",
                "\"type\":\"chrysanthemum\",\"color\":\"green\"",
                "\"type\":\"dahlia\",\"color\":\"orange\"",
                "\"type\":\"peony\",\"color\":\"purple\",\"change\":\"gold\"",
                "\"type\":\"peony\",\"color\":\"red\",\"color2\":\"white\"",
                "\"type\":\"ring\",\"color\":\"aqua\",\"angle\":0",
                "\"type\":\"saturn\",\"color\":\"purple\",\"color2\":\"gold\"",
                "\"type\":\"palm\",\"tail\":true",
                "\"type\":\"crossette\",\"color\":\"white\",\"color2\":\"gold\"",
                "\"type\":\"crackle\"",
                "\"type\":\"strobe\"",
                "\"type\":\"horsetail\"",
                "\"type\":\"brocade\",\"whistle\":true",
                "\"type\":\"willow\"",
                "\"type\":\"kamuro\",\"color\":\"silver\"",
                "\"type\":\"shape\",\"shape\":\"heart\",\"color\":\"pink\"",
                "\"type\":\"shape\",\"text\":\"2027\",\"color\":\"gold\",\"size\":42",
                "\"type\":\"fan\",\"color\":\"gold\"",
                "\"type\":\"mine\",\"color\":\"green\",\"color2\":\"red\"",
                "\"type\":\"comet\",\"color\":\"silver\",\"h\":90",
                "\"type\":\"salute\"",
        };
        double t = 4.0;
        for (int i = 0; i < cues.length; i++) {
            if (i > 0) b.append(",\n");
            b.append("{\"t\":").append(t).append(',').append(cues[i]).append('}');
            t += cues[i].contains("willow") || cues[i].contains("kamuro") ? 7.0 : 4.5;
        }
        return b.append("\n]}").toString();
    }

    /** 성능 시험: 30초 동안 불꽃을 겹겹이 쏟아붓는다(피날레보다 무겁게). */
    public static String stress() {
        return """
                {"name":"stress","wind":[2,0.5],"cues":[
                 {"t":3,"type":"kamuro","x":-90,"repeat":{"count":40,"dt":0.7,"dx":4.5,"mirror":true}},
                 {"t":3.3,"type":"chrysanthemum","x":-60,"h":95,"repeat":{"count":60,"dt":0.45,"dx":2,"mirror":true,"colors":["red","green","blue","gold","purple","white"]}},
                 {"t":4,"type":"willow","x":0,"h":125,"size":44,"repeat":{"count":25,"dt":1.1,"dx":0}},
                 {"t":5,"type":"crackle","x":-30,"h":80,"repeat":{"count":30,"dt":0.9,"dx":2,"mirror":true}},
                 {"t":6,"type":"fan","x":-70,"repeat":{"count":20,"dt":1.2,"dx":7,"mirror":true}},
                 {"t":30,"type":"salute","x":-50,"h":100,"repeat":{"count":6,"dt":0.18,"dx":20}}
                ]}""";
    }

    /** config 폴더에 처음 두는 형식 예시. */
    public static String example() {
        return """
                {
                  "name": "example",
                  "wind": [1.5, 0],
                  "cues": [
                    {"t": 0, "type": "salute", "h": 90},
                    {"t": 0.5, "type": "peony", "x": -40, "color": "red", "pistil": "white"},
                    {"t": 0.5, "type": "peony", "x": 40, "color": "red", "pistil": "white"},
                    {"t": 3, "type": "chrysanthemum", "x": -60, "color": "green", "repeat": {"count": 5, "dt": 0.3, "dx": 30}},
                    {"t": 6, "type": "shape", "text": "2027", "color": "gold", "size": 45, "h": 125},
                    {"t": 9, "type": "willow", "repeat": {"count": 4, "dt": 0.4, "dx": 25, "mirror": true}},
                    {"t": 9.5, "type": "fan", "x": 0, "color": "gold", "spread": 80}
                  ]
                }
                """;
    }
}
