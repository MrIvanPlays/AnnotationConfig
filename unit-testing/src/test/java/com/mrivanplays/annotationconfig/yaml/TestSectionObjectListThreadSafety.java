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

package com.mrivanplays.annotationconfig.yaml;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

class TestSectionObjectListThreadSafety {

    private static final int THREADS = 4;

    @Test
    void aReadStartedBeforeAnUpdateSeesTheEntriesBeforeIt() {
        SectionObjectList<String> list = listOf("a", "b");
        final Iterator<Map.Entry<String, String>> iterator = list.iterator();
        final Stream<Map.Entry<String, String>> stream = list.stream();
        final Map<String, String> map = list.getAsMap();

        list.update("c", "c");
        list.update("a", null);
        list.update("b", "changed");

        List<String> iterated = new ArrayList<>();
        iterator.forEachRemaining(entry -> iterated.add(entry.getKey() + "=" + entry.getValue()));
        assertEquals(List.of("a=a", "b=b"), iterated);
        assertEquals(List.of("a", "b"), stream.map(Map.Entry::getKey).toList());
        assertEquals(Map.of("a", "a", "b", "b"), map);
        assertEquals(List.of("b", "c"), List.copyOf(list.getAsMap().keySet()));
        assertEquals("changed", list.get("b"));
        assertNull(list.get("a"));
    }

    @Test
    void anUpdatedKeyKeepsItsPlace() {
        SectionObjectList<String> list = listOf("a", "b", "c");
        list.update("b", "changed");
        list.update("d", null);

        assertEquals(List.of("a", "b", "c"), List.copyOf(list.getAsMap().keySet()));
    }

    @Test
    void concurrentUpdatesAreAllKept() throws Exception {
        SectionObjectList<String> list = listOf("start");
        int perThread = 500;
        runTogether(thread -> {
            for (int i = 0; i < perThread; i++) {
                list.update(thread + "-" + i, "v");
            }
            return null;
        });

        assertEquals(1 + THREADS * perThread, list.getAsMap().size());
        for (int thread = 0; thread < THREADS; thread++) {
            for (int i = 0; i < perThread; i++) {
                assertEquals("v", list.get(thread + "-" + i));
            }
        }
    }

    @Test
    void readersSeeEveryUpdateWholeOrNotAtAll() throws Exception {
        // the writer adds 0, 1, 2, ... in order, so every state the list passes through holds the keys
        // 0 to n - 1 in that order
        SectionObjectList<String> list = listOf("0");
        AtomicBoolean done = new AtomicBoolean();
        Thread writer = new Thread(() -> {
            for (int i = 1; i < 2000; i++) {
                list.update(String.valueOf(i), "v");
            }
            done.set(true);
        });
        writer.start();
        try {
            runTogether(thread -> {
                while (!done.get()) {
                    List<String> keys = switch (thread % 3) {
                        case 0 -> {
                            List<String> iterated = new ArrayList<>();
                            list.forEach(entry -> iterated.add(entry.getKey()));
                            yield iterated;
                        }
                        case 1 -> list.stream().map(Map.Entry::getKey).toList();
                        default -> List.copyOf(list.getAsMap().keySet());
                    };
                    for (int i = 0; i < keys.size(); i++) {
                        assertEquals(String.valueOf(i), keys.get(i), () -> "keys: " + keys);
                    }
                }
                return null;
            });
        } finally {
            writer.join();
        }
        assertEquals(2000, list.getAsMap().size());
    }

    // <editor-fold desc="Thread safety: subjects">
    private interface Task {
        @SuppressWarnings("SameReturnValue")
        Void run(int thread) throws Exception;
    }

    private static SectionObjectList<String> listOf(String... keys) {
        SectionObjectList.SectionObjectListBuilder<String> builder = SectionObjectList.newBuilderForType(String.class);
        for (String key : keys) {
            builder.defaultValue(key, key);
        }
        return builder.build();
    }

    /// Runs `task` on [#THREADS] threads that start together, and rethrows the first failure.
    private static void runTogether(Task task) throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(THREADS);
        try {
            CountDownLatch start = new CountDownLatch(1);
            List<Future<Void>> futures = new ArrayList<>();
            for (int thread = 0; thread < THREADS; thread++) {
                int index = thread;
                futures.add(executor.submit(() -> {
                    start.await();
                    return task.run(index);
                }));
            }
            start.countDown();
            for (Future<Void> future : futures) {
                future.get(30, TimeUnit.SECONDS);
            }
        } finally {
            executor.shutdownNow();
        }
    }
    // </editor-fold>
}
