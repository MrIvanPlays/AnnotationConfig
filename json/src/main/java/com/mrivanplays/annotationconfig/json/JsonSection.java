/*
 * Copyright (c) Ivan Pekov 2026
 * Copyright (c) Contributors 2026
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all
 * copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE SOFTWARE.
 */

package com.mrivanplays.annotationconfig.json;

import com.google.gson.Gson;
import com.google.gson.JsonSyntaxException;
import com.google.gson.TypeAdapter;
import com.google.gson.TypeAdapterFactory;
import com.google.gson.annotations.JsonAdapter;
import com.google.gson.reflect.TypeToken;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import com.google.gson.stream.JsonWriter;
import com.mrivanplays.annotationconfig.core.resolver.NoOptionsException;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/// What a JSON file holds. Reading one fails on a key that is twice in the same object, at any depth: in a
/// map, Gson does so only for the map's own keys, and the last value wins in the objects inside it.
///
/// The annotation makes every [Gson] instance read it so, also one of the user's. It is not a map itself,
/// as Gson would read it with its adapter for maps.
@JsonAdapter(JsonSection.AdapterFactory.class)
@NullMarked
record JsonSection(Map<String, @Nullable Object> values) {

    static final class AdapterFactory implements TypeAdapterFactory {

        @Override
        @SuppressWarnings("unchecked")
        public <T> TypeAdapter<T> create(Gson gson, TypeToken<T> type) {
            return (TypeAdapter<T>) new Adapter(gson.getAdapter(Object.class));
        }
    }

    private static final class Adapter extends TypeAdapter<JsonSection> {

        /// Reads the values that are no object or array, as the Gson instance is set to.
        private final TypeAdapter<@Nullable Object> scalars;

        Adapter(TypeAdapter<@Nullable Object> scalars) {
            this.scalars = scalars;
        }

        @Override
        public JsonSection read(JsonReader in) throws IOException {
            JsonToken start = in.peek();
            if (start != JsonToken.BEGIN_OBJECT) {
                String found = start == JsonToken.BEGIN_ARRAY ? "a list" : "'" + this.scalars.read(in) + "'";
                throw new NoOptionsException(found);
            }
            return new JsonSection(this.readObject(in));
        }

        private Map<String, @Nullable Object> readObject(JsonReader in) throws IOException {
            Map<String, @Nullable Object> values = new LinkedHashMap<>();
            in.beginObject();
            while (in.hasNext()) {
                String key = in.nextName();
                if (values.containsKey(key)) {
                    throw new JsonSyntaxException("Duplicate key '" + key + "'; at path " + in.getPath());
                }
                values.put(key, this.readValue(in));
            }
            in.endObject();
            return values;
        }

        private @Nullable Object readValue(JsonReader in) throws IOException {
            return switch (in.peek()) {
                case BEGIN_OBJECT -> this.readObject(in);
                case BEGIN_ARRAY -> {
                    List<@Nullable Object> elements = new ArrayList<>();
                    in.beginArray();
                    while (in.hasNext()) {
                        elements.add(this.readValue(in));
                    }
                    in.endArray();
                    yield elements;
                }
                default -> this.scalars.read(in);
            };
        }

        @Override
        public void write(JsonWriter out, JsonSection section) {
            throw new UnsupportedOperationException("Only read");
        }
    }
}
