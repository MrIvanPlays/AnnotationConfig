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

import com.mrivanplays.annotationconfig.core.resolver.MultilineString;
import com.mrivanplays.annotationconfig.core.resolver.NoOptionsException;
import com.mrivanplays.annotationconfig.core.resolver.ValueReader;
import com.mrivanplays.annotationconfig.core.resolver.ValueWriter;
import com.mrivanplays.annotationconfig.core.resolver.settings.Settings;
import com.mrivanplays.annotationconfig.core.serialization.DataObject;
import com.mrivanplays.annotationconfig.core.utils.LinesHelper;
import com.mrivanplays.annotationconfig.core.utils.MapUtils;
import com.mrivanplays.annotationconfig.core.utils.StringBuilderWriter;
import java.io.IOException;
import java.io.Reader;
import java.io.Serial;
import java.io.StringReader;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.lang.reflect.Array;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Objects;
import java.util.SequencedMap;
import java.util.Set;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;
import org.yaml.snakeyaml.DumperOptions;
import org.yaml.snakeyaml.DumperOptions.FlowStyle;
import org.yaml.snakeyaml.DumperOptions.ScalarStyle;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.comments.CommentLine;
import org.yaml.snakeyaml.comments.CommentType;
import org.yaml.snakeyaml.constructor.AbstractConstruct;
import org.yaml.snakeyaml.constructor.Construct;
import org.yaml.snakeyaml.constructor.Constructor;
import org.yaml.snakeyaml.emitter.Emitter;
import org.yaml.snakeyaml.error.YAMLException;
import org.yaml.snakeyaml.events.AliasEvent;
import org.yaml.snakeyaml.events.CollectionStartEvent;
import org.yaml.snakeyaml.events.CommentEvent;
import org.yaml.snakeyaml.events.DocumentEndEvent;
import org.yaml.snakeyaml.events.DocumentStartEvent;
import org.yaml.snakeyaml.events.Event;
import org.yaml.snakeyaml.events.ImplicitTuple;
import org.yaml.snakeyaml.events.MappingEndEvent;
import org.yaml.snakeyaml.events.MappingStartEvent;
import org.yaml.snakeyaml.events.NodeEvent;
import org.yaml.snakeyaml.events.ScalarEvent;
import org.yaml.snakeyaml.events.SequenceEndEvent;
import org.yaml.snakeyaml.events.SequenceStartEvent;
import org.yaml.snakeyaml.events.StreamEndEvent;
import org.yaml.snakeyaml.events.StreamStartEvent;
import org.yaml.snakeyaml.nodes.MappingNode;
import org.yaml.snakeyaml.nodes.Node;
import org.yaml.snakeyaml.nodes.NodeId;
import org.yaml.snakeyaml.nodes.NodeTuple;
import org.yaml.snakeyaml.nodes.ScalarNode;
import org.yaml.snakeyaml.nodes.SequenceNode;
import org.yaml.snakeyaml.nodes.Tag;
import org.yaml.snakeyaml.parser.Parser;
import org.yaml.snakeyaml.parser.ParserImpl;
import org.yaml.snakeyaml.reader.StreamReader;
import org.yaml.snakeyaml.representer.Representer;
import org.yaml.snakeyaml.resolver.Resolver;

/// Writes values as YAML using SnakeYAML (2.x). The values are converted into a SnakeYAML node
/// tree, and the comments are attached to the key nodes, so SnakeYAML takes care of indentation,
/// quoting and escaping.
///
/// The Yaml instance comes from `settings.get(YamlConfig.YAML_INSTANCE)`. A configured instance
/// must be created with `DumperOptions.setProcessComments(true)`, otherwise SnakeYAML drops the
/// comments. Without a configured instance, one default instance is created on first use and
/// reused. The node tree of the default instance goes straight to SnakeYAML's [Emitter] (see
/// `NodeEmitter`); a configured instance writes it with [Yaml#serialize(Node,Writer)], which uses
/// its own options and resolver.
///
/// Comment lookup uses the dotted path of the key from the root (`database.pool.max`). Comments for
/// keys inside list elements are not written.
///
/// @author claude, Ivan Pekov
/// @since 3.1.0
@NullMarked
public final class YamlHandler implements ValueReader, ValueWriter {

    /// Used when no instance is configured. Created on first use, then reused for every write.
    @Nullable
    private DefaultInstance defaultInstance;

    @Override
    public Map<String, @Nullable Object> read(Reader reader, Settings settings) {
        boolean rejectDuplicates =
                settings.get(YamlConfig.REJECT_DUPLICATE_KEYS).orElse(false);
        Yaml configured = settings.get(YamlConfig.YAML_INSTANCE).orElse(null);
        if (configured != null) {
            synchronized (configured) {
                String text = readAll(reader);
                return rejectDuplicates ? loadChecked(configured, text) : load(configured, text);
            }
        }
        DefaultInstance instance = defaultInstance();
        // read whole, so that a document EventReader leaves to SnakeYAML can be read a second time
        String text = readAll(reader);
        // a constructor is not thread safe (the timestamp constructor keeps a Calendar)
        synchronized (instance.yaml()) {
            // Not decided from the text: `&`, `*` and `!` in strings and comments ("people & mobs",
            // "&aHello", "Welcome!") are common, and only the parser tells them from anchors, aliases
            // and tags. What EventReader leaves to SnakeYAML is read twice, which only rare documents
            // need.
            Map<String, @Nullable Object> values = new EventReader(instance, rejectDuplicates).read(text);
            if (values != null) {
                return values;
            }
            return rejectDuplicates ? loadChecked(instance.yaml(), text) : load(instance.yaml(), text);
        }
    }

    /// What `EventReader` reads from the text with the default instance, or `null` if it leaves the
    /// text to SnakeYAML; for tests.
    @Nullable
    Map<String, @Nullable Object> readEvents(String text) {
        DefaultInstance instance = defaultInstance();
        synchronized (instance.yaml()) {
            return new EventReader(instance, false).read(text);
        }
    }

    /// What the default instance's [Yaml#loadAs(Reader,Class)] reads from the text; for tests.
    Map<String, @Nullable Object> readWithSnakeYaml(String text) {
        DefaultInstance instance = defaultInstance();
        synchronized (instance.yaml()) {
            return load(instance.yaml(), text);
        }
    }

    /// Whether `scalar` is a value. A null, such as `~` or nothing after `---`, is a document without options.
    private static boolean isText(ScalarEvent scalar) {
        return scalar.getTag() == null
                && !Tag.NULL.equals(new Resolver()
                        .resolve(
                                NodeId.scalar,
                                scalar.getValue(),
                                scalar.getImplicit().canOmitTagInPlainScalar()));
    }

    private static Map<String, @Nullable Object> load(Yaml yaml, String text) {
        // SnakeYAML makes an empty map of a list, without an error; its error for text is about Java classes
        for (Event event : yaml.parse(new StringReader(text))) {
            if (event instanceof SequenceStartEvent) {
                throw new NoOptionsException("a list");
            }
            if (event instanceof ScalarEvent scalar && isText(scalar)) {
                throw new NoOptionsException("'" + scalar.getValue() + "'");
            }
            if (event instanceof NodeEvent) {
                break;
            }
        }
        //noinspection unchecked: SnakeYAML returns a raw map
        return Objects.requireNonNullElse(
                yaml.loadAs(new StringReader(text), LinkedHashMap.class), Collections.emptyMap());
    }

    /// Only for a configured instance or a document the event reader cannot handle. Check the
    /// composed mappings before SnakeYAML flattens merges, without changing a shared Yaml's options.
    private static Map<String, @Nullable Object> loadChecked(Yaml yaml, String text) {
        try {
            Node root = yaml.compose(new StringReader(text));
            if (root != null) {
                new DuplicateChecker().check(root);
            }
            return load(yaml, text);
        } catch (org.yaml.snakeyaml.constructor.DuplicateKeyException e) {
            throw new DuplicateKeyException(e);
        }
    }

    /// Compares the keys of mappings as [DataObject] reads them, as text. A tag it has no constructor
    /// for, which a configured instance may have, is compared as it is written.
    private static final class DuplicateChecker extends ExactDecimalConstructor {

        // An alias can refer back to a node we are visiting.
        private final Set<Node> visited = Collections.newSetFromMap(new IdentityHashMap<>());

        DuplicateChecker() {
            super(new LoaderOptions());
            // SnakeYAML's constructor for unknown tags, which fails, is under the null key
            this.yamlConstructors.put(null, new AbstractConstruct() {
                @Override
                public Object construct(Node node) {
                    return node.getTag() + " "
                            + switch (node) {
                                case ScalarNode scalar -> scalar.getValue();
                                case SequenceNode sequence -> constructSequence(sequence);
                                case MappingNode mapping -> constructMapping(mapping);
                                default -> throw new IllegalStateException("Unexpected node " + node);
                            };
                }
            });
        }

        void check(Node node) {
            if (node instanceof ScalarNode || !this.visited.add(node)) {
                return;
            }
            if (node instanceof MappingNode mapping) {
                Set<String> keys = new HashSet<>();
                for (NodeTuple tuple : mapping.getValue()) {
                    Node keyNode = tuple.getKeyNode();
                    this.check(keyNode);
                    if (!Tag.MERGE.equals(keyNode.getTag())) {
                        String key = this.text(keyNode);
                        if (key != null && !keys.add(key)) {
                            throw new DuplicateKeyException(key, keyNode.getStartMark());
                        }
                    }
                    this.check(tuple.getValueNode());
                }
            } else if (node instanceof SequenceNode sequence) {
                sequence.getValue().forEach(this::check);
            }
        }

        /// The text of a key, or `null` if it can't be built: a malformed or recursive one, which is
        /// left to the load.
        private @Nullable String text(Node key) {
            try {
                return String.valueOf(this.constructObject(key));
            } catch (RuntimeException | StackOverflowError e) {
                return null;
            }
        }
    }

    private static String readAll(Reader reader) {
        StringBuilder text = new StringBuilder();
        // the size of SnakeYAML's StreamReader buffer: a larger one costs small configs more
        // allocation than the whole load saves
        char[] buffer = new char[1024];
        try {
            for (int read = reader.read(buffer); read != -1; read = reader.read(buffer)) {
                text.append(buffer, 0, read);
            }
        } catch (IOException e) {
            // what SnakeYAML's StreamReader throws when its reader fails
            throw new YAMLException(e);
        }
        return text.toString();
    }

    /// The modeline of the YAML language server, which VS Code's YAML extension and others use.
    @Override
    public String schemaComment(String schema) {
        return "# yaml-language-server: $schema=" + schema;
    }

    @Override
    public void write(
            Map<String, @Nullable Object> values,
            Map<String, List<String>> fieldComments,
            Writer writer,
            Settings settings)
            throws IOException {
        Yaml configured = settings.get(YamlConfig.YAML_INSTANCE).orElse(null);
        StringBuilderWriter output = new StringBuilderWriter();
        String rootPath = fieldComments.isEmpty() ? null : "";
        Set<String> sections = MapUtils.parentPaths(fieldComments);
        if (configured == null) {
            // Numbers and booleans are built by hand, so the instance's representer isn't used, and its
            // options and resolver are only read: no lock is needed.
            DefaultInstance instance = defaultInstance();
            MappingNode root =
                    new TreeBuilder(instance.yaml(), fieldComments, sections, true).mapping(values, rootPath, true);
            if (root.getValue().isEmpty()) {
                return;
            }
            DumperOptions options = instance.options();
            new NodeEmitter(new Emitter(output, options), instance.resolver(), options).emit(root);
        } else {
            // A YAML instance is not thread safe (its representer keeps state while converting values),
            // so only one thread may use it at a time. Numbers and booleans go through its representer,
            // which may represent them differently.
            synchronized (configured) {
                MappingNode root =
                        new TreeBuilder(configured, fieldComments, sections, false).mapping(values, rootPath, true);
                if (root.getValue().isEmpty()) {
                    return;
                }
                // uses the instance's own options and resolver
                configured.serialize(root, output);
            }
        }
        output.writeTo(writer);
    }

    private synchronized DefaultInstance defaultInstance() {
        DefaultInstance instance = this.defaultInstance;
        if (instance == null) {
            DumperOptions options = new DumperOptions();
            // required, otherwise comments are silently dropped
            options.setProcessComments(true);
            options.setDefaultFlowStyle(FlowStyle.BLOCK);
            options.setIndent(2);
            // list items are indented under their key
            options.setIndicatorIndent(2);
            options.setIndentWithIndicator(true);
            // don't wrap long strings
            options.setSplitLines(false);
            // what new Yaml(options) creates, but decimals are read exactly
            LoaderOptions loaderOptions = new LoaderOptions();
            Resolver resolver = new Resolver();
            ExactDecimalConstructor constructor = new ExactDecimalConstructor(loaderOptions);
            Yaml yaml = new Yaml(constructor, new Representer(options), options, loaderOptions, resolver);
            instance = new DefaultInstance(yaml, options, resolver, loaderOptions, constructor);
            this.defaultInstance = instance;
        }
        return instance;
    }

    /// The default instance with the options, resolver and constructor it was created with, which
    /// [Yaml] doesn't give out: `NodeEmitter` and `EventReader` need them.
    private record DefaultInstance(
            Yaml yaml,
            DumperOptions options,
            Resolver resolver,
            LoaderOptions loaderOptions,
            ExactDecimalConstructor constructor) {}

    /// Reads a document into the maps, lists and values the default instance's
    /// [Yaml#loadAs(Reader,Class)] gives, straight from the parser's events: SnakeYAML's `Composer`
    /// builds a node tree first, which its `Constructor` then walks, tracking every node in identity
    /// maps for anchors and recursion. Skipping both makes loads 12 to 26% faster (`BENCHMARKS.md`).
    ///
    /// Each scalar is still resolved by the instance's [Resolver] and built by its constructor, so
    /// values are the same. Anchors, aliases, the standard scalar tags (`!!str`, `!!binary`, ...) and
    /// merge keys of aliased maps (`<<: *base`, `<<: [*a, *b]`) are read as SnakeYAML reads them; an
    /// alias gives the same object as its anchor. The rest is left to SnakeYAML: [#read(String)]
    /// returns `null`, and the document is loaded again with [Yaml#loadAs(Reader,Class)]. That is an
    /// invalid document (so SnakeYAML throws its own exception), a root that is not a map, a list or
    /// map as a key, a tag on a list or map, a custom tag, a list or map that holds an alias of
    /// itself, an inline map as a merge key's value, and nesting or aliases beyond SnakeYAML's
    /// limits.
    private static final class EventReader {

        /// Thrown to leave a document to SnakeYAML; without a stack trace, as it is never shown.
        private static final RuntimeException UNSUPPORTED =
                new RuntimeException("left to SnakeYAML", null, false, false) {};

        /// Stands for a merge key (`<<`) where a mapping's keys are collected.
        private static final Object MERGE = new Object();

        /// The tags of scalars that the default constructor builds from a scalar.
        private static final Set<Tag> SCALAR_TAGS =
                Set.of(Tag.STR, Tag.NULL, Tag.BOOL, Tag.INT, Tag.FLOAT, Tag.BINARY, Tag.TIMESTAMP);

        private final Resolver resolver;
        private final ExactDecimalConstructor constructor;
        private final LoaderOptions options;
        private final boolean rejectDuplicates;

        /// The anchors read so far, created by the first one.
        @Nullable
        private Map<String, Anchor> anchors;

        private int depth;
        private int collectionAliases;

        EventReader(DefaultInstance instance, boolean rejectDuplicates) {
            this.rejectDuplicates = rejectDuplicates;
            this.resolver = instance.resolver();
            this.constructor = instance.constructor();
            this.options = instance.loaderOptions();
        }

        /// @return the values, or `null` if the document is left to SnakeYAML
        @Nullable
        Map<String, @Nullable Object> read(String text) {
            // as Yaml#loadAs(Reader, Class) creates it
            Parser parser = new ParserImpl(new StreamReader(new StringReader(text)), options);
            try {
                expect(parser.getEvent(), Event.ID.StreamStart);
                expect(parser.getEvent(), Event.ID.DocumentStart);
                // Yaml#loadAs with a map type fails for any other document, and reads a null as no map
                Event first = parser.getEvent();
                if (!(first instanceof MappingStartEvent start)) {
                    // its error is about Java classes, unless the document is invalid
                    Object value = node(parser, first);
                    expect(parser.getEvent(), Event.ID.DocumentEnd);
                    expect(parser.getEvent(), Event.ID.StreamEnd);
                    if (value == null) {
                        return null;
                    }
                    throw new NoOptionsException(value instanceof List ? "a list" : "'" + value + "'");
                }
                Map<@Nullable Object, @Nullable Object> root = mapping(parser, start);
                expect(parser.getEvent(), Event.ID.DocumentEnd);
                // another document fails in SnakeYAML
                expect(parser.getEvent(), Event.ID.StreamEnd);
                //noinspection unchecked,rawtypes: a key can be a number, which DataObject reads as text
                return (Map) root;
            } catch (DuplicateKeyException | NoOptionsException e) {
                throw e;
            } catch (RuntimeException e) {
                // UNSUPPORTED, or an invalid document: SnakeYAML reads it again and throws its exception
                return null;
            }
        }

        private static void expect(Event event, Event.ID id) {
            if (!event.is(id)) {
                throw UNSUPPORTED;
            }
        }

        private @Nullable Object node(Parser parser, Event event) {
            return switch (event) {
                case ScalarEvent scalar -> scalar(scalar, tag(scalar));
                case MappingStartEvent start -> mapping(parser, start);
                case SequenceStartEvent start -> sequence(parser, start);
                case AliasEvent alias -> alias(alias, true);
                // a comment event, which the default LoaderOptions don't create
                default -> throw UNSUPPORTED;
            };
        }

        private Map<@Nullable Object, @Nullable Object> mapping(Parser parser, MappingStartEvent start) {
            Anchor pending = enter(start);
            SequencedMap<@Nullable Object, @Nullable Object> map = new LinkedHashMap<>();
            // the keys and values in order once a merge key is read, MERGE followed by the merged maps
            List<@Nullable Object> tuples = null;
            // the mapping's own keys as text, which DataObject reads them as; overriding a merged key is
            // legal
            Set<String> ownKeys = rejectDuplicates ? new HashSet<>() : null;
            for (Event event = parser.getEvent(); !(event instanceof MappingEndEvent); event = parser.getEvent()) {
                Object key = key(event);
                if (key == MERGE) {
                    if (tuples == null) {
                        tuples = tuplesOf(map);
                    }
                    tuples.add(MERGE);
                    tuples.add(merged(parser, parser.getEvent()));
                    continue;
                }
                if (ownKeys != null && !ownKeys.add(String.valueOf(key))) {
                    throw new DuplicateKeyException(key, event.getStartMark());
                }
                Object value = node(parser, parser.getEvent());
                if (tuples == null) {
                    // SnakeYAML drops the earlier one of two equal keys, so the key moves to where it was
                    // last written
                    map.putLast(key, value);
                } else {
                    tuples.add(key);
                    tuples.add(value);
                }
            }
            Map<@Nullable Object, @Nullable Object> read = tuples == null ? map : merge(tuples);
            exit(start, pending, read);
            return read;
        }

        /// The keys and values of `map` in order, as [#merge(List)] takes them.
        private static List<@Nullable Object> tuplesOf(Map<@Nullable Object, @Nullable Object> map) {
            List<@Nullable Object> tuples = new ArrayList<>();
            map.forEach((key, value) -> {
                tuples.add(key);
                tuples.add(value);
            });
            return tuples;
        }

        private List<@Nullable Object> sequence(Parser parser, SequenceStartEvent start) {
            Anchor pending = enter(start);
            List<@Nullable Object> list = new ArrayList<>();
            for (Event event = parser.getEvent(); !(event instanceof SequenceEndEvent); event = parser.getEvent()) {
                list.add(node(parser, event));
            }
            exit(start, pending, list);
            return list;
        }

        /// Checks what SnakeYAML's `Composer` checks for a collection, and registers its anchor as
        /// pending until the collection is read.
        ///
        /// @return the pending anchor, or `null` if the collection has none
        private @Nullable Anchor enter(CollectionStartEvent start) {
            // a tag such as !!set or !!omap builds another type; nesting deeper than SnakeYAML allows
            // fails there
            if (!untagged(start.getTag()) || ++depth >= options.getNestingDepthLimit()) {
                throw UNSUPPORTED;
            }
            String name = start.getAnchor();
            if (name == null) {
                return null;
            }
            Anchor pending = new Anchor(null, true, false);
            anchors().put(name, pending);
            return pending;
        }

        private void exit(CollectionStartEvent start, @Nullable Anchor pending, Object value) {
            depth--;
            // unless an anchor of the same name inside it replaced it, as in SnakeYAML
            if (pending != null && anchors().get(start.getAnchor()) == pending) {
                anchors().put(start.getAnchor(), new Anchor(value, true, true));
            }
        }

        /// `!` is a non-specific tag, which SnakeYAML resolves as if there were none.
        private static boolean untagged(@Nullable String tag) {
            return tag == null || tag.equals("!");
        }

        /// @return a key, or `MERGE` for a merge key
        private @Nullable Object key(Event event) {
            if (event instanceof ScalarEvent scalar) {
                Tag tag = tag(scalar);
                if (Tag.MERGE.equals(tag)) {
                    return MERGE;
                }
                return scalar(scalar, tag);
            }
            if (event instanceof AliasEvent alias) {
                return alias(alias, false);
            }
            // a list or map, which SnakeYAML hashes first to find recursion
            throw UNSUPPORTED;
        }

        /// The tag SnakeYAML's `Composer` gives a scalar.
        private Tag tag(ScalarEvent event) {
            String tag = event.getTag();
            Tag resolved = untagged(tag)
                    ? resolver.resolve(
                            NodeId.scalar, event.getValue(), event.getImplicit().canOmitTagInPlainScalar())
                    : new Tag(tag);
            // a custom tag, which SnakeYAML checks with its TagInspector, a tag that builds a list or
            // map, and a merge key, which only some places allow
            if (!SCALAR_TAGS.contains(resolved) && !(Tag.MERGE.equals(resolved) && tag == null)) {
                throw UNSUPPORTED;
            }
            // a merge key that SnakeYAML would also merge where an alias of it is used
            if (Tag.MERGE.equals(resolved) && event.getAnchor() != null) {
                throw UNSUPPORTED;
            }
            return resolved;
        }

        private @Nullable Object scalar(ScalarEvent event, Tag tag) {
            if (Tag.MERGE.equals(tag)) {
                // a merge key as a value or a list element: what SnakeYAML builds there is left to it
                throw UNSUPPORTED;
            }
            // what SnakeYAML's string constructor returns
            Object value = Tag.STR.equals(tag)
                    ? event.getValue()
                    : constructor.scalar(new ScalarNode(
                            tag,
                            untagged(event.getTag()),
                            event.getValue(),
                            event.getStartMark(),
                            event.getEndMark(),
                            event.getScalarStyle()));
            if (event.getAnchor() != null) {
                anchors().put(event.getAnchor(), new Anchor(value, false, true));
            }
            return value;
        }

        /// The object of an alias's anchor, the same one SnakeYAML gives.
        ///
        /// @param collections whether the anchor may be a list or map
        private @Nullable Object alias(AliasEvent event, boolean collections) {
            Anchor anchor = anchors == null ? null : anchors.get(event.getAnchor());
            // an undefined anchor fails in SnakeYAML; a collection that holds an alias of itself is
            // built in two steps there
            if (anchor == null || !anchor.read() || (anchor.collection() && !collections)) {
                throw UNSUPPORTED;
            }
            // SnakeYAML rejects more aliases of collections than its limit
            if (anchor.collection() && ++collectionAliases > options.getMaxAliasesForCollections()) {
                throw UNSUPPORTED;
            }
            return anchor.value();
        }

        /// The maps a merge key's value names: an alias of a map, or a list of them. An inline map is
        /// left to SnakeYAML, which merges its tuples before removing its duplicate keys; anything else
        /// fails there.
        private List<Map<?, ?>> merged(Parser parser, Event event) {
            if (event instanceof AliasEvent alias) {
                return List.of(mergedMap(alias));
            }
            if (event instanceof SequenceStartEvent start
                    && start.getAnchor() == null
                    && untagged(start.getTag())
                    && depth + 1 < options.getNestingDepthLimit()) {
                List<Map<?, ?>> maps = new ArrayList<>();
                for (Event element = parser.getEvent();
                        !(element instanceof SequenceEndEvent);
                        element = parser.getEvent()) {
                    if (!(element instanceof AliasEvent alias)) {
                        throw UNSUPPORTED;
                    }
                    maps.add(mergedMap(alias));
                }
                return maps;
            }
            throw UNSUPPORTED;
        }

        private Map<?, ?> mergedMap(AliasEvent alias) {
            if (!(alias(alias, true) instanceof Map<?, ?> map)) {
                throw UNSUPPORTED;
            }
            return map;
        }

        /// The map SnakeYAML's `SafeConstructor#flattenMapping` makes of a mapping with merge keys. Of
        /// two equal keys of the mapping's own only the last counts. A merged key is added where it is
        /// first merged, unless the mapping has it already; the mapping's own key replaces the value of
        /// a merged one, where that is.
        ///
        /// @param tuples the keys and values in order, `MERGE` followed by the merged maps
        private static Map<@Nullable Object, @Nullable Object> merge(List<@Nullable Object> tuples) {
            Map<@Nullable Object, Integer> last = new HashMap<>();
            for (int i = 0; i < tuples.size(); i += 2) {
                if (tuples.get(i) != MERGE) {
                    last.put(tuples.get(i), i);
                }
            }
            Map<@Nullable Object, @Nullable Object> map = new LinkedHashMap<>();
            for (int i = 0; i < tuples.size(); i += 2) {
                Object key = tuples.get(i);
                Object value = tuples.get(i + 1);
                if (key != MERGE) {
                    if (last.get(key) == i) {
                        map.put(key, value);
                    }
                    continue;
                }
                // the merged maps, a list that merged() made
                for (Object merged : (List<?>) Objects.requireNonNull(value)) {
                    for (Entry<?, ?> entry : ((Map<?, ?>) merged).entrySet()) {
                        if (!map.containsKey(entry.getKey())) {
                            map.put(entry.getKey(), entry.getValue());
                        }
                    }
                }
            }
            return map;
        }

        private Map<String, Anchor> anchors() {
            Map<String, Anchor> anchors = this.anchors;
            if (anchors == null) {
                anchors = new HashMap<>();
                this.anchors = anchors;
            }
            return anchors;
        }

        /// An anchor's object; a collection's isn't `read` until its end.
        private record Anchor(@Nullable Object value, boolean collection, boolean read) {}
    }

    /// Gives the events of a node tree built by `TreeBuilder` for the default instance straight to
    /// the [Emitter]: the events SnakeYAML's `Serializer` gives for the same tree, at less than half
    /// its cost. The `Serializer` walks the tree once more to find nodes that appear twice, which
    /// need an anchor, and tracks each node it writes in two sets; `TreeBuilder` creates a new node
    /// for every value, so there are none. It also resolves the implicit tag of every scalar twice (a
    /// few regular expressions each), which is only needed where it can change the output:
    ///
    /// - The emitter reads the first flag of an [ImplicitTuple] (whether the tag can be left out of a
    ///   plain scalar) only for a scalar whose style is plain. The second flag (whether it can be
    ///   left out of a quoted scalar) is whether the tag is `str`, the tag every scalar resolves to
    ///   without looking at its text.
    /// - Integers, booleans and `null` are built in `TreeBuilder#scalar` and `TreeBuilder#item` from
    ///   values whose text always resolves to their own tag.
    /// - Decimals as `Double#toString` writes them (`isDecimal`) always resolve to `float`. Other
    ///   decimals (whose text may resolve to another tag, as a `BigDecimal`'s `10` does) and plain
    ///   strings (keys and enums: `yes` must be quoted) are resolved. Plain strings are mostly keys
    ///   that repeat in every element of a list, so their result is kept for write.
    ///
    /// Strings are given to the emitter without their tag, as it never writes it for them: either
    /// flag lets it leave the tag out. Given the tag, it would format it (`!!str`) for every key only
    /// to count its length when it decides whether the key fits on one line, so a key that the tag
    /// would make too long still gets it.
    ///
    /// The default instance's options write no explicit document start or end, version directive or
    /// tag directives, so the `Serializer` gives no other events for them.
    private static final class NodeEmitter {

        /// Integers, booleans and `null`, and decimals that resolve to `float`: their text resolves to
        /// their tag, which is not `str`.
        private static final ImplicitTuple TYPED = new ImplicitTuple(true, false);

        /// A decimal whose text resolves to another tag, which the emitter then writes.
        private static final ImplicitTuple TAGGED = new ImplicitTuple(false, false);

        /// A plain string whose text resolves to `str`, and every quoted or block string.
        private static final ImplicitTuple STRING = new ImplicitTuple(true, true);

        /// A plain string whose text resolves to another tag, which the emitter then quotes.
        private static final ImplicitTuple QUOTED_STRING = new ImplicitTuple(false, true);

        /// The length the emitter adds for the tag of a string, `!!str`, to the length of a key.
        private static final int STRING_TAG_LENGTH = "!!str".length();

        private final Emitter emitter;
        private final Resolver resolver;

        /// Strings at least this long are given with their tag: as keys, the tag's length could change
        /// whether they fit on one line.
        private final int taggedStringLength;

        private final Map<String, ImplicitTuple> plainStrings = new HashMap<>();

        NodeEmitter(Emitter emitter, Resolver resolver, DumperOptions options) {
            this.emitter = emitter;
            this.resolver = resolver;
            this.taggedStringLength = options.getMaxSimpleKeyLength() - STRING_TAG_LENGTH;
        }

        void emit(Node root) {
            try {
                emitter.emit(new StreamStartEvent(null, null));
                emitter.emit(new DocumentStartEvent(null, null, false, null, null));
                node(root);
                emitter.emit(new DocumentEndEvent(null, null, false));
                emitter.emit(new StreamEndEvent(null, null));
            } catch (IOException e) {
                // the emitter writes to a StringBuilder, which never fails
                throw new UncheckedIOException(e);
            }
        }

        // Over 325 bytes of bytecode on purpose: it is recursive, and split into smaller methods the JIT
        // inlined it into itself, which made dumps up to 5% slower
        private void node(Node node) throws IOException {
            List<CommentLine> comments = node.getBlockComments();
            if (comments != null) {
                for (CommentLine line : comments) {
                    emitter.emit(new CommentEvent(line.getCommentType(), line.getValue(), null, null));
                }
            }
            switch (node) {
                case ScalarNode scalar -> {
                    Tag tag = scalar.getTag();
                    String value = scalar.getValue();
                    ScalarStyle style = scalar.getScalarStyle();
                    String tagValue =
                            tag.equals(Tag.STR) && value.length() < taggedStringLength ? null : tag.getValue();
                    emitter.emit(
                            new ScalarEvent(null, tagValue, implicit(tag, value, style), value, null, null, style));
                }
                case SequenceNode sequence -> {
                    emitter.emit(new SequenceStartEvent(
                            null, Tag.SEQ.getValue(), true, null, null, sequence.getFlowStyle()));
                    for (Node item : sequence.getValue()) {
                        node(item);
                    }
                    emitter.emit(new SequenceEndEvent(null, null));
                }
                case MappingNode mapping -> {
                    emitter.emit(
                            new MappingStartEvent(null, Tag.MAP.getValue(), true, null, null, mapping.getFlowStyle()));
                    for (NodeTuple tuple : mapping.getValue()) {
                        node(tuple.getKeyNode());
                        node(tuple.getValueNode());
                    }
                    emitter.emit(new MappingEndEvent(null, null));
                }
                default -> throw new IllegalStateException("Unexpected node " + node);
            }
        }

        private ImplicitTuple implicit(Tag tag, String value, ScalarStyle style) {
            if (tag.equals(Tag.STR)) {
                if (style != ScalarStyle.PLAIN) {
                    return STRING;
                }
                ImplicitTuple tuple = plainStrings.get(value);
                if (tuple == null) {
                    tuple = resolves(value, Tag.STR) ? STRING : QUOTED_STRING;
                    plainStrings.put(value, tuple);
                }
                return tuple;
            }
            if (tag.equals(Tag.FLOAT)) {
                return isDecimal(value) || resolves(value, Tag.FLOAT) ? TYPED : TAGGED;
            }
            return TYPED;
        }

        private boolean resolves(String value, Tag tag) {
            return resolver.resolve(NodeId.scalar, value, true).equals(tag);
        }

        /// Whether `text` is a decimal as [Double#toString(double)] and [Float#toString(float)] write
        /// it (`-1.5`, `1.0E-5`), or `.NaN`, `.inf` or `-.inf`, which the resolver reads as `float`: no
        /// expression it tries before (`int`) matches text with a `.`, and its `float` expression
        /// matches these. It runs both for every decimal, which took a seventh of a write.
        private static boolean isDecimal(String text) {
            if (text.equals(".NaN") || text.equals(".inf") || text.equals("-.inf")) {
                return true;
            }
            int length = text.length();
            int start = !text.isEmpty() && text.charAt(0) == '-' ? 1 : 0;
            int point = digits(text, start);
            if (point == start || point == length || text.charAt(point) != '.') {
                return false;
            }
            int end = digits(text, point + 1);
            if (end == point + 1) {
                return false;
            }
            if (end == length) {
                return true;
            }
            if (text.charAt(end) != 'E') {
                return false;
            }
            int exponent = end + 1 < length && text.charAt(end + 1) == '-' ? end + 2 : end + 1;
            int exponentEnd = digits(text, exponent);
            return exponentEnd != exponent && exponentEnd == length;
        }

        /// The index of the first character at or after `from` that is not a digit.
        private static int digits(String text, int from) {
            int index = from;
            while (index < text.length() && text.charAt(index) >= '0' && text.charAt(index) <= '9') {
                index++;
            }
            return index;
        }
    }

    /// An unquoted date, whose text is the one in the file, for a `String` or a key of a map. That of a [Date] is
    /// `Fri Jan 02 02:00:00 EET 2026`.
    private static final class DateText extends Date {

        @Serial
        private static final long serialVersionUID = 1L;

        private final String text;

        DateText(Date date, String text) {
            super(date.getTime());
            this.text = text;
        }

        @Override
        public String toString() {
            return this.text;
        }
    }

    /// SnakeYAML's default constructor, except that a date keeps its text (see [DateText]), and a decimal a `double`
    /// can't hold exactly, such as
    /// `0.12345678901234567890`, is read as a `BigDecimal`: SnakeYAML reads every decimal as a
    /// `double`, so a `BigDecimal` field wouldn't read back what was written. Other decimals are
    /// read as `Double`.
    private static class ExactDecimalConstructor extends Constructor {

        ExactDecimalConstructor(LoaderOptions options) {
            super(options);
            this.yamlConstructors.put(Tag.FLOAT, new ExactFloat());
            this.yamlConstructors.put(Tag.TIMESTAMP, new ConstructYamlTimestamp() {
                @Override
                public Object construct(Node node) {
                    return new DateText((Date) super.construct(node), ((ScalarNode) node).getValue());
                }
            });
        }

        /// Builds a scalar with an implicit tag as [#constructObject(Node)] does, without its
        /// bookkeeping for anchors and recursion, which a scalar without an anchor doesn't need.
        ///
        /// @throws RuntimeException `EventReader.UNSUPPORTED` if the tag has no constructor
        @Nullable
        Object scalar(ScalarNode node) {
            Construct construct = yamlConstructors.get(node.getTag());
            if (construct == null) {
                throw EventReader.UNSUPPORTED;
            }
            return construct.construct(node);
        }

        private final class ExactFloat extends ConstructYamlFloat {

            @Override
            public Object construct(Node node) {
                Object value = super.construct(node);
                if (!(value instanceof Double read) || read.isNaN() || read.isInfinite()) {
                    return value;
                }
                BigDecimal exact;
                try {
                    exact = new BigDecimal(constructScalar((ScalarNode) node).replace("_", ""));
                } catch (NumberFormatException e) {
                    // a YAML 1.1 form BigDecimal doesn't read, such as 190:20:30.15
                    return value;
                }
                // BigDecimal.valueOf gives the shortest decimal that is the double
                return exact.compareTo(BigDecimal.valueOf(read)) == 0 ? value : exact;
            }
        }
    }

    /// Converts plain Java values into a SnakeYAML node tree. Created once per write call.
    ///
    /// @param sections the dotted paths of the maps that hold a commented key, at any depth (`a` and
    ///   `a.b` for `a.b.c`): in other maps the dotted paths of the keys aren't built, as nothing is
    ///   found under them
    /// @param fastScalars whether numbers and booleans may be built directly instead of through
    ///   [Yaml#represent(Object)], which is only correct for the default instance
    private record TreeBuilder(
            Yaml yaml, Map<String, List<String>> comments, Set<String> sections, boolean fastScalars) {

        /// The node the default instance's representer would create for a number or boolean (see
        /// SnakeYAML's `SafeRepresenter.RepresentNumber` and `RepresentBoolean`), without its per-call
        /// bookkeeping: [Yaml#represent(Object)] clears an identity map every time.
        private static ScalarNode scalar(Object value) {
            if (value instanceof Boolean bool) {
                return new ScalarNode(Tag.BOOL, bool.toString(), null, null, ScalarStyle.PLAIN);
            }
            if (value instanceof Byte
                    || value instanceof Short
                    || value instanceof Integer
                    || value instanceof Long
                    || value instanceof BigInteger) {
                return new ScalarNode(Tag.INT, value.toString(), null, null, ScalarStyle.PLAIN);
            }
            return new ScalarNode(Tag.FLOAT, textOf(value), null, null, ScalarStyle.PLAIN);
        }

        private static String textOf(Object value) {
            // the same checks as SnakeYAML: a Float NaN is not equal to Double.NaN, so it is written as
            // Float.toString writes it
            if (value.equals(Double.NaN)) {
                return ".NaN";
            }
            if (value.equals(Double.POSITIVE_INFINITY)) {
                return ".inf";
            }
            return value.equals(Double.NEGATIVE_INFINITY) ? "-.inf" : value.toString();
        }

        private static ScalarNode multiline(MultilineString multiline) {
            String text = multiline.getString();
            char marker = multiline.getMarkerChar();
            ScalarStyle style;
            if (text.indexOf('\n') < 0) {
                // single line: nothing to fold or keep
                style = ScalarStyle.DOUBLE_QUOTED;
            } else {
                style = switch (marker) {
                    case '|' -> ScalarStyle.LITERAL;
                    case '>' -> ScalarStyle.FOLDED;
                    case '"' -> ScalarStyle.DOUBLE_QUOTED;
                    default ->
                        throw new IllegalArgumentException(
                                "Invalid multiline string character '" + marker + "' for YAML");
                };
            }
            return new ScalarNode(Tag.STR, text, null, null, style);
        }

        /// Builds the node of `map`, with the comments of its keys.
        ///
        /// @param path dotted path of this map ("" for the root), or null to write no comments below it
        /// @param topLevel true for the root map: a blank line is added between its entries
        MappingNode mapping(Map<?, ?> map, @Nullable String path, boolean topLevel) {
            // no commented key below this map: no dotted paths are built
            boolean commented = path != null && (path.isEmpty() || sections.contains(path));
            List<NodeTuple> tuples = new ArrayList<>(map.size());
            for (Entry<?, ?> entry : map.entrySet()) {
                Object entryValue = entry.getValue();
                if (entryValue == null) {
                    // YAML has no "absent" value, so null entries are skipped
                    continue;
                }
                String key = String.valueOf(entry.getKey());
                String childPath = null;
                if (commented) {
                    childPath = path.isEmpty() ? key : path + "." + key;
                }
                Node value = node(entryValue, childPath);

                List<CommentLine> lines = new ArrayList<>(0);
                if (topLevel && !tuples.isEmpty()) {
                    lines.add(new CommentLine(null, null, "", CommentType.BLANK_LINE));
                }
                if (childPath != null) {
                    addComments(lines, comments.get(childPath));
                }
                //noinspection DataFlowIssue: never null; childPath, which can be key, is checked for null
                tuples.add(new NodeTuple(keyNode(key, lines), value));
            }
            return new MappingNode(Tag.MAP, tuples, FlowStyle.BLOCK);
        }

        private static ScalarNode keyNode(String key, List<CommentLine> comments) {
            // SnakeYAML quotes a plain key where it has to, but writes one with a line break over several
            // lines, which can't be read back if a line ends with a colon
            ScalarStyle style = LinesHelper.hasLineBreak(key) ? ScalarStyle.DOUBLE_QUOTED : ScalarStyle.PLAIN;
            ScalarNode node = new ScalarNode(Tag.STR, key, null, null, style);
            if (!comments.isEmpty()) {
                node.setBlockComments(comments);
            }
            return node;
        }

        private Node node(Object value, @Nullable String path) {
            if (value instanceof Map<?, ?> map) {
                return mapping(map, path, false);
            }
            if (value instanceof Collection<?> collection) {
                List<Node> items = new ArrayList<>(collection.size());
                for (Object item : collection) {
                    items.add(item(item));
                }
                return new SequenceNode(Tag.SEQ, items, FlowStyle.BLOCK);
            }
            // primitive and object arrays, written as [a, b, c]
            if (value.getClass().isArray()) {
                int length = Array.getLength(value);
                List<Node> items = new ArrayList<>(length);
                for (int i = 0; i < length; i++) {
                    items.add(item(Array.get(value, i)));
                }
                return new SequenceNode(Tag.SEQ, items, FlowStyle.FLOW);
            }
            if (value instanceof MultilineString multiline) {
                return multiline(multiline);
            }
            // a character is written as text: in plain style SnakeYAML's emitter would write NEL
            // (U+0085) single-quoted as a raw line break, which reads back as a space
            if (value instanceof String || value instanceof Character) {
                return new ScalarNode(Tag.STR, value.toString(), null, null, ScalarStyle.DOUBLE_QUOTED);
            }
            if (value instanceof Number || value instanceof Boolean) {
                // correct tag and formatting (.nan, .inf, ...)
                return fastScalars ? scalar(value) : yaml.represent(value);
            }
            // enums and anything else: plain text, SnakeYAML quotes it if it would be ambiguous
            return new ScalarNode(Tag.STR, String.valueOf(value), null, null, ScalarStyle.PLAIN);
        }

        /// List and array elements: no comments, and null is written as an explicit null.
        private Node item(@Nullable Object value) {
            if (value == null) {
                return new ScalarNode(Tag.NULL, "null", null, null, ScalarStyle.PLAIN);
            }
            return node(value, null);
        }

        private static void addComments(List<CommentLine> lines, @Nullable List<String> found) {
            if (found == null) {
                return;
            }
            for (String comment : found) {
                // one '#' per line
                for (String line : LinesHelper.split(comment)) {
                    String text = line.isEmpty() ? "" : " " + LinesHelper.escapeControls(line);
                    lines.add(new CommentLine(null, null, text, CommentType.BLOCK));
                }
            }
        }
    }
}
