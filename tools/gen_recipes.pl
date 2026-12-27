#!/usr/bin/perl
# Generates the crafting-table recipes of the port from the legacy WitcheryRecipes.java (shaped, shapeless and addRecipe calls).
# Run from the witchery_port_to1.21 folder: perl tools/gen_recipes.pl
# Vanilla obfuscated names are resolved with the table below (derived from the order of the 1.7.10 Items/Blocks classes).
use strict;
use warnings;

my $ref  = 'refs/auram-witchery-1.20.1/old-1.7.10/com/emoniph/witchery';
my $out  = $ARGV[0] // 'witchery-neoforge-26.2/src/main/resources/data/witchery/recipe';
my $legacyContent = 'witchery-neoforge-26.2/src/main/java/com/witcheryport/registry/LegacyContent.java';

sub slurp { open my $f, '<:encoding(UTF-8)', $_[0] or die "$_[0]: $!"; local $/; my $s = <$f>; close $f; return $s; }

my $recipes = slurp("$ref/WitcheryRecipes.java");
my $items   = slurp("$ref/WitcheryItems.java");
my $blocks  = slurp("$ref/WitcheryBlocks.java");
my $general = slurp("$ref/item/ItemGeneral.java");
my $content = slurp($legacyContent);

# names the port registers
my %known;
for my $list (qw(ITEMS INGREDIENTS BLOCKS)) {
    if ($content =~ /List<String>\s+$list\s*=\s*List\.of\((.*?)\);/s) {
        my $body = $1;
        while ($body =~ /"([^"]+)"/g) {
            my $n = $1;
            $known{$list eq 'INGREDIENTS' ? "ingredient_$n" : $n} = 1;
        }
    }
}

my (%item_field, %block_field, %generic);
while ($items  =~ /\b([A-Z][A-Z0-9_]*)\s*=\s*.*?func_77655_b\("witchery:(\w+)"\)/g)  { $item_field{$1}  = lc $2; }
while ($blocks =~ /\b([A-Z][A-Z0-9_]*)\s*=\s*.*?func_149663_c\("witchery:(\w+)"\)/g) { $block_field{$1} = lc $2; }
while ($general =~ /this\.(item\w+)\s*=.*?\(\s*\d+(?:\s*,\s*\d+)*\s*,\s*"(\w+)"/g)      { $generic{$1}     = 'ingredient_' . lc $2; }

# the poppets (Witchery.Items.POPPET.x.createStack() and the local variables of the recipe file)
my %poppet = (unboundPoppet => 'poppet', earthPoppet => 'poppet_protectearth', waterPoppet => 'poppet_protectwater', foodPoppet => 'poppet_protectstarvation',
    firePoppet => 'poppet_protectfire', antiVoodooPoppet => 'poppet_protectvoodoo', poppetProectionPoppet => 'poppet_protectpoppet',
    poppetProtectionPoppet => 'poppet_protectpoppet', voodooPoppet => 'poppet_voodoo', toolPoppet => 'poppet_protecttool', armorPoppet => 'poppet_protectarmor',
    deathPoppet => 'poppet_protectdeath', avoidDeathPoppet => 'poppet_protectdeath', vampiricPoppet => 'poppet_vampiric');
# the wood variants (metadata 0, 1, 2 = rowan, alder, hawthorn)
my %wood_block = (PLANKS => 'witchwood', LOG => 'witchlog', SAPLING => 'witchsapling', LEAVES => 'witchleaves');
my @wood_suffix = ('', '_alder', '_hawthorn');

my %vanilla_item = (
    field_151157_am => 'cooked_porkchop', field_151064_bs => 'magma_cream', field_151147_al => 'porkchop', field_151042_j => 'iron_ingot',
    field_151083_be => 'cooked_beef', field_151082_bd => 'beef', field_151077_bg => 'cooked_chicken', field_151076_bf => 'chicken',
    field_151078_bh => 'rotten_flesh', field_151116_aA => 'leather', field_151072_bj => 'blaze_rod', field_151045_i => 'diamond',
    field_151043_k => 'gold_ingot', field_151007_F => 'string', field_151170_bI => 'poisonous_potato', field_151156_bN => 'nether_star',
    field_151129_at => 'lava_bucket', field_151065_br => 'blaze_powder', field_151008_G => 'feather', field_151174_bG => 'potato',
    field_151145_ak => 'flint', field_151137_ax => 'redstone', field_151131_as => 'water_bucket', field_151122_aG => 'book',
    field_151121_aF => 'paper', field_151117_aB => 'milk_bucket', field_151113_aN => 'clock', field_151107_aW => 'repeater',
    field_151105_aU => 'cake', field_151103_aS => 'bone', field_151102_aT => 'sugar', field_151097_aZ => 'shears',
    field_151075_bm => 'nether_wart', field_151073_bk => 'ghast_tear', field_151070_bp => 'spider_eye', field_151069_bo => 'glass_bottle',
    field_151055_y => 'stick', field_151048_u => 'diamond_sword', field_151034_e => 'apple', field_151010_B => 'golden_sword',
    field_151119_aD => 'clay_ball', field_151066_bu => 'cauldron', field_151166_bC => 'emerald', field_151074_bl => 'gold_nugget', field_151115_aP => 'cod',
    field_151133_ar => 'bucket', field_151114_aO => 'glowstone_dust', field_151016_H => 'gunpowder', field_151128_bU => 'quartz', field_151123_aH => 'slime_ball',
    field_151060_bw => 'glistering_melon_slice', field_151071_bq => 'fermented_spider_eye',
);
my %vanilla_block = (
    field_150348_b => 'stone', field_150460_al => 'furnace', field_150453_bW => 'daylight_detector', field_150443_bT => 'heavy_weighted_pressure_plate',
    field_150428_aP => 'jack_o_lantern', field_150424_aL => 'netherrack', field_150417_aV => 'stone_bricks', field_150390_bg => 'stone_brick_stairs',
    field_150364_r => 'oak_log', field_150359_w => 'glass', field_150351_n => 'gravel', field_150325_L => 'white_wool',
    field_150392_bi => 'lily_pad', field_150346_d => 'dirt', field_150327_N => 'dandelion', field_150339_S => 'iron_block',
    field_150411_aY => 'iron_bars', field_150478_aa => 'torch', field_150321_G => 'cobweb', field_150433_aE => 'snow_block',
);
my %locals = (ash => 'witchery:ingredient_ashwood', bone => 'minecraft:bone', cloth => 'witchery:ingredient_darkcloth',
              kobolditeIngot => 'witchery:ingredient_kobolditeingot');
$locals{$_} = "witchery:$poppet{$_}" for keys %poppet;
# other local ItemStack variables of the recipe file: resolved from their definitions
my %localexpr;
while ($recipes =~ /ItemStacks+(w+)s*=s*(.*?);
/g) { $localexpr{$1} = $2; }

# index of the matching closing parenthesis for the one at $pos, string literals skipped
sub match_paren {
    my ($s, $pos) = @_;
    my $depth = 0;
    for (my $i = $pos; $i < length $s; $i++) {
        my $c = substr($s, $i, 1);
        if ($c eq '"') { $i++; $i++ while substr($s, $i, 1) ne '"' || substr($s, $i - 1, 1) eq '\\'; next; }
        if ($c eq "'") { $i += 2; next if substr($s, $i, 1) eq "'"; }
        $depth++ if $c eq '(' || $c eq '{' || $c eq '[';
        $depth-- if $c eq ')' || $c eq '}' || $c eq ']';
        return $i if $depth == 0;
    }
    return -1;
}

# split at top-level commas
sub split_args {
    my ($s) = @_;
    my (@parts, $depth, $cur);
    $depth = 0; $cur = '';
    for (my $i = 0; $i < length $s; $i++) {
        my $c = substr($s, $i, 1);
        if ($c eq '"') {
            my $j = $i + 1; $j++ while substr($s, $j, 1) ne '"';
            $cur .= substr($s, $i, $j - $i + 1); $i = $j; next;
        }
        if ($c eq "'") { $cur .= substr($s, $i, 3); $i += 2; next; }
        $depth++ if $c eq '(' || $c eq '{' || $c eq '[';
        $depth-- if $c eq ')' || $c eq '}' || $c eq ']';
        if ($c eq ',' && $depth == 0) { push @parts, $cur; $cur = ''; next; }
        $cur .= $c;
    }
    push @parts, $cur if $cur =~ /\S/;
    s/^\s+|\s+$//g for @parts;
    return @parts;
}

# a token -> (id, count) or undef
sub stack {
    my ($tok) = @_;
    return ($locals{$tok}, 1) if exists $locals{$tok};
    if (exists $localexpr{$tok} && $localexpr{$tok} ne $tok) { return stack($localexpr{$tok}); }
    if ($tok eq 'new ItemStack(Items.field_151144_bL)') { return ('minecraft:skeleton_skull', 1); }
    if ($tok eq 'new ItemStack(Items.field_151144_bL, 1, 1)') { return ('minecraft:wither_skeleton_skull', 1); }
    if ($tok =~ /^Dye\.BONE_MEAL\.createStack\((\d*)\)$/) { return ('minecraft:bone_meal', $1 eq '' ? 1 : $1); }
    if ($tok =~ /^Dye\.INK_SAC\.createStack\((\d*)\)$/)   { return ('minecraft:ink_sac', $1 eq '' ? 1 : $1); }
    if ($tok =~ /^Witchery\.Items\.POPPET\.(\w+)\.createStack\((\d*)\)$/) {
        my $name = $poppet{$1} or return;
        return ("witchery:$name", $2 eq '' ? 1 : $2);
    }
    if ($tok =~ /^new ItemStack\(Witchery\.Blocks\.(PLANKS|LOG|SAPLING|LEAVES),\s*(\d+)(?:,\s*(\d+))?\)$/) {
        my ($which, $count, $meta) = ($1, $2, defined $3 ? $3 : 0);
        return unless $meta <= 2;
        return ("witchery:$wood_block{$which}$wood_suffix[$meta]", $count);
    }
    if ($tok =~ /^new ItemStack\(Witchery\.Blocks\.(PLANKS|LOG|SAPLING|LEAVES)\)$/) {
        return ("witchery:$wood_block{$1}", 1);
    }
    if ($tok =~ /^new ItemStack\(Blocks\.field_150333_U, 1, 5\)$/) { return ('minecraft:stone_brick_slab', 1); }
    if ($tok =~ /^Witchery\.Items\.GENERIC\.(item\w+)\.createStack\((\d*)\)$/) {
        my $name = $generic{$1} or return;
        return unless $known{$name};
        return ("witchery:$name", $2 eq '' ? 1 : $2);
    }
    if ($tok =~ /^new ItemStack\((.*)\)$/s) {
        my @a = split_args($1);
        my ($what, $count, $meta) = ($a[0], defined $a[1] ? $a[1] : 1, $a[2]);
        return unless $count =~ /^\d+$/;
        my $id;
        if    ($what =~ /^Items\.(field_\w+)$/)           { $id = $vanilla_item{$1}  ? "minecraft:$vanilla_item{$1}"  : undef; }
        elsif ($what =~ /^Blocks\.(field_\w+)$/)          { $id = $vanilla_block{$1} ? "minecraft:$vanilla_block{$1}" : undef; }
        elsif ($what =~ /^Witchery\.Items\.(\w+)$/)       { my $n = $item_field{$1};  $id = $n && $known{$n} ? "witchery:$n" : undef; }
        elsif ($what =~ /^Witchery\.Blocks\.(\w+)$/)      { my $n = $block_field{$1}; $id = $n && $known{$n} ? "witchery:$n" : undef; }
        return unless $id;
        if (defined $meta && $meta ne '0' && $meta ne '32767') { return; }
        return ($id, $count);
    }
    return;
}

mkdir $out unless -d $out;
my ($made, @skipped) = (0);
my %used_names;
while ($recipes =~ /GameRegistry\.(addShapedRecipe|addShapelessRecipe|addRecipe)\(/g) {
    my $kind = $1;
    my $open = pos($recipes) - 1;
    my $close = match_paren($recipes, $open);
    next if $close < 0;
    my $body = substr($recipes, $open + 1, $close - $open - 1);
    my $line = () = substr($recipes, 0, $open) =~ /\n/g;
    $line++;
    my @top = split_args($body);
    next unless @top == 2 && $top[1] =~ /^new Object\[\]\{(.*)\}$/s;
    my ($resultTok, $objects) = ($top[0], $1);
    my @elems = split_args($objects);
    my ($rid, $rcount) = stack($resultTok);
    unless ($rid) { push @skipped, "line $line: result $resultTok"; next; }
    $rcount = 1 unless $rcount;
    my $conditions = $rid eq 'witchery:statuegoddess'
        ? "  \"neoforge:conditions\": [{ \"type\": \"witchery:allow_statue_goddess_recipe\" }],\n" : '';
    my %json;
    if ($kind eq 'addShapelessRecipe') {
        my @ing;
        my $bad;
        for my $e (@elems) { my ($id) = stack($e); unless ($id) { $bad = $e; last; } push @ing, $id; }
        if ($bad) { push @skipped, "line $line: ingredient $bad"; next; }
        next if @ing > 9;
        (my $path = $rid) =~ s/^.*://;
        my $n = ++$used_names{$path};
        my $file = "$out/craft_${path}_$n.json";
        open my $f, '>:encoding(UTF-8)', $file or die;
        print $f "{\n$conditions  \"type\": \"minecraft:crafting_shapeless\",\n  \"category\": \"misc\",\n  \"ingredients\": [" . join(', ', map { "\"$_\"" } @ing) . "],\n  \"result\": { \"id\": \"$rid\", \"count\": $rcount }\n}\n";
        close $f;
        $made++;
    } else {
        my @rows;
        while (@elems && $elems[0] =~ /^"(.*)"$/) { push @rows, $1; shift @elems; }
        my %key;
        my $bad;
        while (@elems) {
            my $c = shift @elems;
            my $tok = shift @elems;
            unless ($c =~ /^'(.)'$/ && defined $tok) { $bad = "key $c"; last; }
            my ($id) = stack($tok);
            unless ($id) { $bad = "ingredient $tok"; last; }
            $key{$1} = $id;
        }
        if ($bad || !@rows) { push @skipped, "line $line: " . ($bad || 'no rows'); next; }
        my %inpattern = map { $_ => 1 } split //, join '', @rows;
        my @missing = grep { $_ ne ' ' && !$key{$_} } keys %inpattern;
        if (@missing) { push @skipped, "line $line: undefined key @missing"; next; }
        (my $path = $rid) =~ s/^.*://;
        my $n = ++$used_names{$path};
        my $file = "$out/craft_${path}_$n.json";
        open my $f, '>:encoding(UTF-8)', $file or die;
        my @keylines = map { "    \"$_\": \"$key{$_}\"" } grep { $inpattern{$_} } sort keys %key;
        print $f "{\n$conditions  \"type\": \"minecraft:crafting_shaped\",\n  \"category\": \"misc\",\n  \"pattern\": [" . join(', ', map { "\"$_\"" } @rows) . "],\n  \"key\": {\n" . join(",\n", @keylines) . "\n  },\n  \"result\": { \"id\": \"$rid\", \"count\": $rcount }\n}\n";
        close $f;
        $made++;
    }
}
print "recipes written: $made\nskipped: " . scalar(@skipped) . "\n";
print "$_\n" for @skipped;
