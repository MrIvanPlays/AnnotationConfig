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

package com.mrivanplays.annotationconfig.core.internal;

import com.mrivanplays.annotationconfig.core.annotations.DeprecatedOption;
import com.mrivanplays.annotationconfig.core.resolver.key.KeyResolver;
import com.mrivanplays.annotationconfig.core.resolver.settings.ACDefaultSettings;
import com.mrivanplays.annotationconfig.core.resolver.settings.Settings;
import com.mrivanplays.annotationconfig.core.serialization.DataObject;
import com.mrivanplays.annotationconfig.core.serialization.FieldTypeSerializer;
import com.mrivanplays.annotationconfig.core.serialization.SerializationContext;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/// Reads one config: sets its fields from the values a file holds.
///
/// @hidden
@NullMarked
final class ConfigLoader {

    private final Settings settings;
    private final KeyResolver keyResolver;
    private final LoadErrors errors;
    // how to set back every field that was set, the last one first; only while a section is read that
    // its rules can still reject
    private @Nullable Deque<Runnable> undo;

    private ConfigLoader(Settings settings) {
        this.settings = settings;
        this.keyResolver = settings.get(ACDefaultSettings.KEY_RESOLVER).orElseThrow();
        this.errors = new LoadErrors(settings);
    }

    /// Reads `values` into the fields of `config`; with `REPORT_ALL_ERRORS`, throws the options that
    /// could not be read once every option is read.
    ///
    /// @param source what is loaded, for the error message
    /// @return whether options are missing
    static boolean load(Object config, Map<String, @Nullable Object> values, Settings settings, String source) {
        ConfigLoader loader = new ConfigLoader(settings);
        boolean missingOptions = loader.setFields(config, values, "");
        loader.errors.throwIfAny(source);
        return missingOptions;
    }

    /// Reads `values` into the fields of `config`, a config or a section.
    ///
    /// @param path the dotted path of the section, "" for the config itself
    /// @return whether options are missing
    private boolean setFields(Object config, Map<String, @Nullable Object> values, String path) {
        String prefix = path.isEmpty() ? "" : path + ".";
        int problems = this.errors.count();
        boolean missingOptions = false;
        ConfigLayout layout = ClassInfo.of(config.getClass()).layout(this.settings);
        FieldInfo rawConfig = layout.rawConfig();
        if (rawConfig != null) {
            this.set(rawConfig, config, new DataObject(values, true));
        }
        for (FieldInfo info : layout.fields()) {
            Object value = this.keyResolver.unbox(info.key(), values);
            boolean missing = value == null;
            boolean section = info.configObject();
            if (value == null || (section && asSection(value) == null)) {
                // nothing reads its class, so an invalid one is found here
                UnreadValues.check(info, config, this.settings);
            }
            if (section) {
                missing |= this.setSection(info, config, value, prefix);
            } else {
                this.setValue(info, config, value, prefix);
            }
            // a deprecated option, or one of a deprecated section, is not written back for
            DeprecatedOption deprecation = info.deprecation();
            if (deprecation == null) {
                missingOptions |= missing;
            } else if (value != null) {
                this.settings
                        .get(ACDefaultSettings.DEPRECATION_HANDLER)
                        .orElseThrow()
                        .handle(prefix + info.key(), deprecation);
            }
        }
        // not with options that failed and kept their values, which the file doesn't have
        if (this.errors.count() == problems) {
            ValidateMethods.Failure failure = ValidateMethods.failure(config, path, this.settings);
            if (failure != null) {
                this.errors.report(path, values, failure);
            }
        }
        return missingOptions;
    }

    /// Reads `value`, `null` if it is missing, as one value into the field `info`.
    ///
    /// @param prefix what precedes the key in the option's path
    private void setValue(FieldInfo info, Object config, @Nullable Object value, String prefix) {
        // an invalid @Serializer, so not collected with REPORT_ALL_ERRORS
        FieldTypeSerializer<Object> serializer = Serializers.of(info);
        Object read;
        try {
            // a scalar read by the default serializer is read without the data object and context
            read = serializer == DefaultSerializer.INSTANCE
                    ? DefaultSerializer.readScalar(value, info.kind())
                    : DefaultSerializer.NOT_SCALAR;
            if (read == DefaultSerializer.NOT_SCALAR) {
                read = serializer.deserialize(
                        new DataObject(value, true),
                        SerializationContext.ofField(info.ensureAccessible(), config, this.settings),
                        info.accessor());
            }
            if (!this.accepts(info, read, value == null)) {
                return;
            }
        } catch (RuntimeException e) {
            this.errors.report(prefix + info.key(), value, e);
            return;
        }
        this.set(info, config, read);
    }

    /// Reads `value`, `null` if it is missing, into the `@ConfigObject` or `@Polymorphic` field
    /// `info`. A missing section keeps the field's value; a value that is no section fails.
    ///
    /// @param prefix what precedes the key in the section's path
    /// @return whether options of the section are missing
    private boolean setSection(FieldInfo info, Object config, @Nullable Object value, String prefix) {
        Map<String, @Nullable Object> values = asSection(value);
        PolymorphicInfo polymorphic = info.polymorphic();
        if (polymorphic != null) {
            // an invalid annotation, so not collected with REPORT_ALL_ERRORS
            polymorphic.checkStaticFields(
                    this.settings.get(ACDefaultSettings.FIND_STATIC_FIELDS).orElseThrow());
            if (values == null) {
                this.reportNoSection(info, value, prefix);
                return false;
            }
            try {
                return this.setPolymorphic(info, polymorphic, config, values, prefix);
            } catch (RuntimeException e) {
                // an unknown discriminator; the options of the section report themselves
                this.errors.report(prefix + info.key(), value, e);
                return false;
            }
        }
        Object section = info.sectionOf(config);
        if (values == null) {
            this.reportNoSection(info, value, prefix);
            return false;
        }
        if (info.type().isRecord()) {
            // can't be filled field by field: it is read whole, and checked as one value
            try {
                Object read = DefaultSerializer.readSection(
                        new DataObject(values, true),
                        SerializationContext.ofField(info.ensureAccessible(), config, this.settings));
                if (this.accepts(info, read, false)) {
                    this.set(info, config, read);
                }
            } catch (RuntimeException e) {
                this.errors.report(prefix + info.key(), value, e);
            }
            return false;
        }
        return this.fill(info, config, section, values, prefix, false);
    }

    /// Reports `value`, read for the section `info`, which is no section; nothing if it is missing.
    private void reportNoSection(FieldInfo info, @Nullable Object value, String prefix) {
        if (value != null) {
            String path = prefix + info.key();
            this.errors.report(path, value, info.needsSection(path, value));
        }
    }

    /// Reads the `@Polymorphic` section `values` into `info`: the value it holds is filled when the
    /// section names its class, and otherwise replaced by a new instance of the class the section
    /// names. An implementation with a serializer, or a record, is read whole.
    ///
    /// @return whether options are missing, the discriminator included
    private boolean setPolymorphic(
            FieldInfo info,
            PolymorphicInfo polymorphic,
            Object config,
            Map<String, @Nullable Object> values,
            String prefix) {
        Object current = info.get(config);
        Class<?> type = polymorphic.typeOf(values, current, () -> info.describeSection(config));
        boolean missingOptions = polymorphic.lacksDiscriminator(values);
        FieldTypeSerializer<Object> own = Serializers.implementation(type);
        boolean sameType = current != null && current.getClass() == type;
        if (own == null && !type.isRecord()) {
            Object section = sameType ? current : ClassInfo.newInstance(type);
            return this.fill(info, config, section, values, prefix, !sameType) || missingOptions;
        }
        // read from the section without the discriminator; an empty section keeps the field's value
        if (!values.isEmpty()) {
            // a record as a record @ConfigObject: the components missing from the section take their values
            // from the record the field holds if it is of that type
            Object read = own == null
                    ? DefaultSerializer.readSection(
                            new DataObject(values, true),
                            SerializationContext.of(sameType ? current : null, type, type, config, this.settings))
                    : PolymorphicSerializer.read(polymorphic, own, values, type, current, config, this.settings);
            if (this.accepts(info, read, false)) {
                this.set(info, config, read);
            }
        }
        return missingOptions;
    }

    /// Reads `values` into `section`, field by field, and checks it with the rules of `info`. A
    /// section that a rule rejects, or keeps the default for, gets back the values it had.
    ///
    /// @param prefix what precedes the key in the section's path
    /// @param replace whether `section` is a new value for `info`, set once it is read and passes the
    ///   rules, so that a failure leaves the field as it was; otherwise it is the field's value
    /// @return whether options are missing
    private boolean fill(
            FieldInfo info,
            Object config,
            Object section,
            Map<String, @Nullable Object> values,
            String prefix,
            boolean replace) {
        String path = prefix + info.key();
        Deque<Runnable> outer = this.undo;
        if (outer == null && !replace && FieldValidation.hasRules(info)) {
            this.undo = new ArrayDeque<>();
        }
        Deque<Runnable> undo = this.undo;
        int before = undo == null ? 0 : undo.size();
        final boolean missingOptions = this.setFields(section, values, path);
        boolean accepted;
        RuntimeException failure = null;
        try {
            accepted = FieldValidation.validate(info, info.key(), section, this.settings);
        } catch (RuntimeException e) {
            failure = e;
            accepted = false;
        }
        if (!accepted && undo != null) {
            while (undo.size() > before) {
                undo.pop().run();
            }
        }
        this.undo = outer;
        if (failure != null) {
            // Report after undoing the changes, as reporting can throw.
            this.errors.report(path, values, failure);
        } else if (replace && accepted) {
            this.set(info, config, section);
        }
        return missingOptions;
    }

    /// Whether the field is set to `read`: not if it is `null` and the option is missing, or the field is
    /// primitive or a section, which can't be `null`, or with `USE_DEFAULT_VALUE`; nor if a rule of the
    /// field keeps the default.
    ///
    /// @throws IllegalArgumentException if a rule rejects the value, or a present option is read as null
    ///   and `@RejectNull` or `FAIL` rejects that
    private boolean accepts(FieldInfo info, @Nullable Object read, boolean missingOption) {
        if (read != null) {
            return FieldValidation.validate(info, info.key(), read, this.settings);
        }
        return !missingOption
                && FieldValidation.checkNullRead(
                        info,
                        this.settings.get(ACDefaultSettings.NULL_READ_HANDLER).orElseThrow())
                && !info.type().isPrimitive()
                && !info.section();
    }

    private void set(FieldInfo info, Object config, @Nullable Object value) {
        if (this.undo != null) {
            Object previous = info.get(config);
            this.undo.push(() -> info.set(config, previous));
        }
        info.set(config, value);
    }

    /// `value` if it is a section, else `null`: a map whose keys are strings, as the readers and the key
    /// resolver make them.
    @SuppressWarnings("unchecked")
    static @Nullable Map<String, @Nullable Object> asSection(@Nullable Object value) {
        return value instanceof Map<?, ?> map ? (Map<String, @Nullable Object>) map : null;
    }
}
