/// YAML configs. [YamlConfig] hands out the resolver; files are read and written with SnakeYAML by
/// [YamlHandler]. A [SectionObjectList] (with its [SectionObjectListSerializer]) writes a list of
/// objects as a section per object. [YamlValueWriter] is the deprecated writer of 3.0.x.
package com.mrivanplays.annotationconfig.yaml;
