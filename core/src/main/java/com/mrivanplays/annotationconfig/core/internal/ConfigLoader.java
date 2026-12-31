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
import com.mrivanplays.annotationconfig.core.resolver.ConfigLoadException;
import com.mrivanplays.annotationconfig.core.resolver.ValidateException;
import com.mrivanplays.annotationconfig.core.resolver.key.KeyResolver;
import com.mrivanplays.annotationconfig.core.resolver.settings.ACDefaultSettings;
import com.mrivanplays.annotationconfig.core.resolver.settings.Settings;
import com.mrivanplays.annotationconfig.core.serialization.DataObject;
import com.mrivanplays.annotationconfig.core.serialization.FieldTypeSerializer;
import com.mrivanplays.annotationconfig.core.serialization.SerializationContext;
import java.util.Map;
import java.util.function.Supplier;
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
    private final UndoLog undo = new UndoLog();
    // whether a rule can still reject the section being read, so that its fields may have to be set back.
    // Remembering every field made loads of small configs a tenth slower
    private boolean undoable;

    private ConfigLoader(Settings settings, String source) {
        this.settings = settings;
        this.keyResolver = settings.getOrThrow(ACDefaultSettings.KEY_RESOLVER);
        this.errors = new LoadErrors(settings, source);
    }

    /// Reads `values` into the fields of `config`.
    ///
    /// @param source what is loaded, for the error message
    /// @return whether options are missing
    /// @throws ConfigLoadException if an option could not be read; with `REPORT_ALL_ERRORS` once every
    ///   option is read, listing all that could not
    static boolean load(Object config, Map<String, @Nullable Object> values, Settings settings, String source) {
        ConfigLoader loader = new ConfigLoader(settings, source);
        boolean missingOptions = loader.undo.during(() -> loader.setFields(config, values, ""));
        loader.errors.throwIfAny();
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
            Object value;
            try {
                value = this.keyResolver.unbox(info.key(), values);
            } catch (RuntimeException e) {
                // such as a dotted key below a value that is no section
                this.errors.report(prefix + info.key(), null, e);
                continue;
            }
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
                        .getOrThrow(ACDefaultSettings.DEPRECATION_HANDLER)
                        .handle(prefix + info.key(), deprecation);
            }
        }
        // not with options that failed and kept their values, which the file doesn't have
        if (this.errors.count() == problems) {
            ValidateException failure = ValidateMethods.failure(config, path, this.settings);
            if (failure != null) {
                this.errors.report(path, values, failure);
            }
        }
        return missingOptions;
    }

    /// Reads `value` as one value into the field `info`, which keeps its value if `value` is `null`: a missing
    /// option is not read, also not by a serializer.
    ///
    /// @param prefix what precedes the key in the option's path
    private void setValue(FieldInfo info, Object config, @Nullable Object value, String prefix) {
        if (value == null) {
            return;
        }
        // an invalid @Serializer, so not collected with REPORT_ALL_ERRORS
        FieldTypeSerializer<Object> serializer = Serializers.of(info);
        this.readInto(info, config, value, prefix, () -> {
            // a scalar read by the default serializer is read without the data object and context
            Object read = serializer == DefaultSerializer.INSTANCE
                    ? DefaultSerializer.readScalar(value, info.kind())
                    : DefaultSerializer.NOT_SCALAR;
            return read != DefaultSerializer.NOT_SCALAR
                    ? read
                    : serializer.deserialize(
                            new DataObject(value, true),
                            SerializationContext.ofField(info.ensureAccessible(), config, this.settings),
                            info.accessor());
        });
    }

    /// Sets the field `info` to what `reader` reads from `value`. If that fails, or the field keeps its value
    /// (see [#accepts]), the object it holds gets back the values it had, as `reader` may have filled it.
    ///
    /// @param value the value of the option
    /// @param prefix what precedes the key in the option's path
    private void readInto(
            FieldInfo info, Object config, Object value, String prefix, Supplier<@Nullable Object> reader) {
        int before = this.undo.size();
        try {
            Object read = reader.get();
            if (this.accepts(info, read)) {
                this.set(info, config, read);
            } else {
                this.undo.undoTo(before);
            }
        } catch (RuntimeException e) {
            this.undo.undoTo(before);
            this.errors.report(prefix + info.key(), value, e);
        }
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
            polymorphic.checkStaticFields(this.settings.getOrThrow(ACDefaultSettings.FIND_STATIC_FIELDS));
            if (values == null) {
                this.reportNoSection(info, value, prefix);
                return false;
            }
            return this.setPolymorphic(info, polymorphic, config, values, prefix);
        }
        Object section = info.sectionOf(config);
        if (values == null) {
            this.reportNoSection(info, value, prefix);
            return false;
        }
        if (info.type().isRecord()) {
            // can't be filled field by field: it is read whole, and checked as one value
            this.readInto(
                    info,
                    config,
                    values,
                    prefix,
                    () -> DefaultSerializer.readSection(
                            values, SerializationContext.ofField(info.ensureAccessible(), config, this.settings)));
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
        Class<?> type;
        FieldTypeSerializer<Object> own;
        boolean sameType;
        Object section;
        try {
            type = polymorphic.typeOf(values, current, () -> info.describeSection(config));
            own = Serializers.implementation(type);
            sameType = current != null && current.getClass() == type;
            // null if it is read whole
            section = own != null || type.isRecord() ? null : sameType ? current : ClassInfo.newInstance(type);
        } catch (RuntimeException e) {
            // such as an unknown discriminator
            this.errors.report(prefix + info.key(), values, e);
            return false;
        }
        boolean missingOptions = polymorphic.lacksDiscriminator(values);
        if (section != null) {
            return this.fill(info, config, section, values, prefix, !sameType) || missingOptions;
        }
        // read from the section without the discriminator; an empty section keeps the field's value
        if (!values.isEmpty()) {
            // a record as a record @ConfigObject: the components missing from the section take their values
            // from the record the field holds if it is of that type
            this.readInto(
                    info,
                    config,
                    values,
                    prefix,
                    () -> own == null
                            ? DefaultSerializer.readSection(
                                    values,
                                    SerializationContext.of(
                                            sameType ? current : null, type, type, config, this.settings))
                            : PolymorphicSerializer.read(
                                    polymorphic, own, values, type, current, config, this.settings));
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
        boolean hasRules;
        try {
            hasRules = FieldValidation.hasRules(info);
        } catch (RuntimeException e) {
            // a rule named by a @Rule can't be created
            this.errors.report(path, values, e);
            return false;
        }
        int before = this.undo.size();
        boolean outer = this.undoable;
        // a new section that is rejected is dropped
        this.undoable = outer || (!replace && hasRules);
        final boolean missingOptions = this.setFields(section, values, path);
        this.undoable = outer;
        try {
            if (!FieldValidation.validate(info, info.key(), section, this.settings)) {
                this.undo.undoTo(before);
            } else if (replace) {
                this.set(info, config, section);
            }
        } catch (RuntimeException e) {
            this.undo.undoTo(before);
            this.errors.report(path, values, e);
        }
        return missingOptions;
    }

    /// Whether the field is set to `read`: not if it is `null` and the field is primitive or a section, which
    /// can't be `null`, or with `USE_DEFAULT_VALUE`; nor if a rule of the field keeps the default.
    ///
    /// @throws IllegalArgumentException if a rule rejects the value, or it is `null` and `@RejectNull` or
    ///   `FAIL` rejects that
    private boolean accepts(FieldInfo info, @Nullable Object read) {
        if (read != null) {
            return FieldValidation.validate(info, info.key(), read, this.settings);
        }
        return FieldValidation.checkNullRead(info, this.settings.getOrThrow(ACDefaultSettings.NULL_READ_HANDLER))
                && !info.type().isPrimitive()
                && !info.section();
    }

    private void set(FieldInfo info, Object config, @Nullable Object value) {
        if (this.undoable) {
            this.undo.remember(info, config);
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
