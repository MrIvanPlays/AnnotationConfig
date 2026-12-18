/// [Comment] writes a comment above an option or a section, or on a config class at the top of the
/// file; [Comments] holds a repeated [Comment]. Formats that can't hold comments write none.
/// Comments can hold placeholders, which are replaced on every dump: see
/// [CommentPlaceholderRegistry].
package com.mrivanplays.annotationconfig.core.annotations.comment;

import com.mrivanplays.annotationconfig.core.resolver.CommentPlaceholderRegistry;
