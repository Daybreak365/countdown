package dev.newyear.countdown.ai;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.TypeAdapter;
import com.google.gson.internal.Streams;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonWriter;
import java.io.IOException;

/**
 * 비어 있을 수 있는 {@link JsonObject} 필드용. Gson 은 null 로 저장한 JsonObject 를 다시 읽을 때 예외를 던져 파일 전체를 못 읽게 한다.
 * {@code @JsonAdapter} 로 붙이면 null 은 Gson 이 알아서 null 로 읽고 쓴다.
 */
public final class NullableJson extends TypeAdapter<JsonObject> {
    @Override
    public JsonObject read(JsonReader in) throws IOException {
        return JsonParser.parseReader(in).getAsJsonObject();
    }

    @Override
    public void write(JsonWriter out, JsonObject v) throws IOException {
        Streams.write(v, out);
    }
}
