#!/usr/bin/perl
# Writes the spawn egg item definitions (two tinted layers with the legacy WitcheryEntities.setEgg colours) and their
# en_us/ru_ru names. Run from witchery_port_to1.21: perl tools/gen_spawn_eggs.pl
# The egg textures themselves (textures/item/spawn_egg*.png) are drawn once by tools/gen_spawn_egg_textures.ps1.
use strict;
use warnings;

my $assets = 'witchery-neoforge-26.2/src/main/resources/assets/witchery';

# port entity name, base colour, spots colour, Russian name (legacy colours; ids renamed as in WitcheryEntities of the port)
my @eggs = (
    ['demon', 9502720, 11430927, 'Демон'],
    ['mandrake', 128271104, 311408, 'Мандрагора'],
    ['treefyd', 5781801, 11217964, 'Древень'],
    ['hornedhuntsman', 11523, 4007964, 'Рогатый охотник'],
    ['ent', 5338965, 5724240, 'Энт'],
    ['owl', 14869218, 6049609, 'Сова'],
    ['toad', 5780254, 3090974, 'Жаба'],
    ['babayaga', 7232598, 3881787, 'Баба-Яга'],
    ['covenwitch', 1118481, 11523, 'Ковенская ведьма'],
    ['nightmare', 983101, 0, 'Кошмар'],
    ['spectre', 1052688, 16299031, 'Призрак'],
    ['poltergeist', 12844917, 12844917, 'Полтергейст'],
    ['banshee', 13683116, 10136945, 'Банши'],
    ['spirit', 16753968, 15649280, 'Дух'],
    ['death', 0, 0, 'Смерть'],
    ['witchhunter', 7893099, 2300953, 'Охотник на ведьм'],
    ['lordoftorment', 9502720, 3346705, 'Повелитель мук'],
    ['imp', 5776143, 16738816, 'Бес'],
    ['mindrake', 19463, 4200704, 'Разумная мандрагора'],
    ['goblin', 10752, 15616, 'Гоблин'],
    ['goblinmog', 10752, 15616, 'Гоблин Мог'],
    ['goblingulg', 10752, 15616, 'Гоблин Гульг'],
    ['leonard', 12152634, 2818048, 'Леонард'],
    ['lostsoul', 12152634, 2818116, 'Потерянная душа'],
    ['wolfman', 2960685, 6316128, 'Вервольф'],
    ['hellhound', 14181632, 5968392, 'Адская гончая'],
    ['werevillager', 5651507, 12422002, 'Житель-оборотень'],
    ['villageguard', 2236962, 5322800, 'Стражник'],
    ['vampire', 5322800, 13369344, 'Вампир'],
    ['lilith', 0, 2818048, 'Лилит'],
    ['wingedmonkey', 6846848, 7574709, 'Крылатая обезьяна'],
    ['reflection', 5596842, 6715391, 'Отражение'],
);

sub write_file {
    my ($path, $text) = @_;
    open(my $fh, '>:raw', $path) or die "$path: $!";
    print $fh $text;
    close $fh;
}

write_file("$assets/models/item/template_spawn_egg.json", <<'EOF');
{
  "parent": "minecraft:item/generated",
  "textures": {
    "layer0": "witchery:item/spawn_egg",
    "layer1": "witchery:item/spawn_egg_overlay"
  }
}
EOF

my (%en, %ru);
for my $egg (@eggs) {
    my ($name, $base, $spots, $ru) = @$egg;
    my $item = "${name}_spawn_egg";
    my ($c1, $c2) = (($base & 0xFFFFFF) | 0xFF000000, ($spots & 0xFFFFFF) | 0xFF000000);
    # constant tints are ARGB ints; Java ints are signed
    $_ -= 4294967296 for $c1, $c2;
    write_file("$assets/items/$item.json", <<"EOF");
{
  "model": {
    "type": "minecraft:model",
    "model": "witchery:item/template_spawn_egg",
    "tints": [
      { "type": "minecraft:constant", "value": $c1 },
      { "type": "minecraft:constant", "value": $c2 }
    ]
  }
}
EOF
    $en{"item.witchery.$item"} = "";
    $ru{"item.witchery.$item"} = "Яйцо призыва: $ru";
}

# add or replace the egg names in the lang files (flat JSON objects, one key per line)
sub update_lang {
    my ($path, $entries, $english) = @_;
    open(my $fh, '<:raw', $path) or die "$path: $!";
    my @lines = grep { !/"item\.witchery\.[a-z]+_spawn_egg"/ } <$fh>;
    close $fh;
    my $text = join('', @lines);
    $text =~ s/\s*\}\s*$//;
    $text =~ s/,\s*$//;
    my $names = '';
    open(my $en_fh, '<:raw', "$assets/lang/en_us.json") or die;
    my $en_text = do { local $/; <$en_fh> };
    close $en_fh;
    for my $egg (@eggs) {
        my $key = "item.witchery.$egg->[0]_spawn_egg";
        my $value = $entries->{$key};
        if ($english) {
            my ($entity) = $en_text =~ /"entity\.witchery\.$egg->[0]":\s*"([^"]*)"/;
            $value = ($entity // ucfirst $egg->[0]) . ' Spawn Egg';
        }
        $names .= ",\r\n    \"$key\":  \"$value\"";
    }
    write_file($path, "$text$names\r\n}\r\n");
}

update_lang("$assets/lang/en_us.json", \%en, 1);
update_lang("$assets/lang/ru_ru.json", \%ru, 0);
print scalar(@eggs), " spawn eggs\n";
