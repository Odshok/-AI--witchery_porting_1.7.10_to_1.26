#!/usr/bin/perl
# Converts a legacy (1.7.10) Techne/ModelBase Java model into a block model JSON with the same boxes.
#
# usage: perl techne_to_json.pl Model.java out.json texture [options]
#   --parts=a,b        only these ModelRenderer fields (default: all)
#   --tex=WxH          texture size (default: the model's textureWidth/Height)
#   --y0=24            block pixel height of the model origin: 24 for tile renderers that rotate 180 around Z and move
#                      down one block, 0 for skull renderers that scale (-1,-1,1) at the block floor
#   --shift=x,y,z      extra offset in block pixels (wall-mounted heads)
#   --particle=tex     particle texture (default: the main texture)
#   --pivot=p:x,y,z;.. rotation points the renderer sets at draw time
#   --pscale=a,b:s     parts the model scales about their own rotation point (children follow)
#   --scale=s          model scale (tile renderers that glScalef the model, e.g. 0.5 for the statues)
#
# Model space has Y pointing down and is drawn mirrored in X, so a box at model (X, Y, Z) lands at block pixels
# (8 - X, y0 - Y, 8 + Z); rotations about X and Y change sign, rotations about Z keep it.
use strict;
use warnings;

my ($in, $out, $texture, @opts) = @ARGV;
die "usage: techne_to_json.pl Model.java out.json texture [options]\n" unless $texture;
my %opt = map { /^--(\w+)=(.*)$/ ? ($1 => $2) : () } @opts;

open my $fh, '<', $in or die "$in: $!";
my $src = do { local $/; <$fh> };
close $fh;

my $num = qr/-?[\d.]+(?:[eE]-?\d+)?/;
my ($texW, $texH) = (64, 32);
$texW = $1 if $src =~ /field_78090_t\s*=\s*(\d+)/;
$texH = $1 if $src =~ /field_78089_u\s*=\s*(\d+)/;
($texW, $texH) = split /x/, $opt{tex} if $opt{tex};
my $y0 = defined $opt{y0} ? $opt{y0} : 24;
my ($sx, $sy, $sz) = $opt{shift} ? split(/,/, $opt{shift}) : (0, 0, 0);
my $sc = defined $opt{scale} ? $opt{scale} : 1;

my %parts;      # name => { u, v, px, py, pz, rx, ry, rz, boxes => [[u,v,x,y,z,w,h,d], ...] }
my @order;
my %groupTex;   # "renderer.box" => [u, v]

sub part {
    my ($name) = @_;
    unless ($parts{$name}) {
        $parts{$name} = { u => 0, v => 0, px => 0, py => 0, pz => 0, rx => 0, ry => 0, rz => 0, boxes => [] };
        push @order, $name;
    }
    return $parts{$name};
}

for my $stmt (split /;/, $src) {
    $stmt =~ s/\s+/ /g;
    if ($stmt =~ /func_78085_a\("([\w.]+)", ($num), ($num)\)/) {
        $groupTex{$1} = [$2, $3];
    }
    if ($stmt =~ /this\.(\w+) = new ModelRenderer\(this, ($num), ($num)\)/) {
        my $p = part($1);
        ($p->{u}, $p->{v}) = ($2, $3);
    } elsif ($stmt =~ /this\.(\w+) = new ModelRenderer\(this, "(\w+)"\)/) {
        part($1)->{group} = $2;
    }
    if ($stmt =~ /this\.(\w+)((?:\.func_78784_a\($num, $num\))?)\.func_7879[0]_a\(($num)F?, ($num)F?, ($num)F?, (\d+), (\d+), (\d+)/
            || $stmt =~ /this\.(\w+)((?:\.func_78784_a\($num, $num\))?)\.func_78789_a\(($num)F?, ($num)F?, ($num)F?, (\d+), (\d+), (\d+)/) {
        my ($name, $texCall, @box) = ($1, $2, $3, $4, $5, $6, $7, $8);
        my $p = part($name);
        my ($u, $v) = ($p->{u}, $p->{v});
        ($u, $v) = ($1, $2) if $texCall && $texCall =~ /func_78784_a\(($num), ($num)\)/;
        push @{$p->{boxes}}, [$u, $v, @box];
    }
    if ($stmt =~ /this\.(\w+)\.func_78786_a\("(\w+)", ($num)F?, ($num)F?, ($num)F?, (\d+), (\d+), (\d+)\)/) {
        my $p = part($1);
        my $tex = $groupTex{"$p->{group}.$2"} || [0, 0];
        push @{$p->{boxes}}, [@$tex, $3, $4, $5, $6, $7, $8];
    }
    if ($stmt =~ /this\.(\w+)\.func_78793_a\(($num)F?, ($num)F?, ($num)F?\)/) {
        my $p = part($1);
        ($p->{px}, $p->{py}, $p->{pz}) = ($2, $3, $4);
    }
    if ($stmt =~ /this\.(\w+)\.func_78792_a\(this\.(\w+)\)/) {
        part($2)->{parent} = $1;
    }
    if ($stmt =~ /setRotat(?:ion|eAngle)\(this\.(\w+), ($num)F?, ($num)F?, ($num)F?\)/) {
        my $p = part($1);
        ($p->{rx}, $p->{ry}, $p->{rz}) = ($2, $3, $4);
    }
    $stmt =~ /this\.(\w+)\.field_78795_f = ($num)F?$/ and part($1)->{rx} = $2;
    $stmt =~ /this\.(\w+)\.field_78796_g = ($num)F?$/ and part($1)->{ry} = $2;
    $stmt =~ /this\.(\w+)\.field_78808_h = ($num)F?$/ and part($1)->{rz} = $2;
}

my %want = $opt{parts} ? map { $_ => 1 } split /,/, $opt{parts} : ();

# --pivot=name:x,y,z;name2:x,y,z overrides rotation points the renderer sets at draw time
for my $spec (split /;/, $opt{pivot} || '') {
    my ($name, $xyz) = split /:/, $spec;
    @{part($name)}{qw(px py pz)} = split /,/, $xyz;
}
# --pscale=a,b:0.21 parts the model's render() scales about their own rotation point (children follow)
my %pscale;
if ($opt{pscale}) {
    my ($names, $s) = split /:/, $opt{pscale};
    $pscale{$_} = $s for split /,/, $names;
}
# children (addChild) hang off their parent's rotation point and scale; the parent's rotation is not composed
for my $name (@order) {
    my @chain;
    for (my $n = $name; defined $n; $n = $parts{$n}{parent}) { unshift @chain, $n; }
    my ($ex, $ey, $ez, $es) = (0, 0, 0, 1);
    for my $n (@chain) {
        my $q = $parts{$n};
        ($ex, $ey, $ez) = ($ex + $es * $q->{px}, $ey + $es * $q->{py}, $ez + $es * $q->{pz});
        $es *= $pscale{$n} // 1;
        warn "warning: $n: rotation of parent $parts{$n}{parent} not applied\n"
            if $q->{parent} && grep { $_ != 0 } @{$parts{$q->{parent}}}{qw(rx ry rz)};
    }
    @{$parts{$name}}{qw(ex ey ez es)} = ($ex, $ey, $ez, $es);
    $parts{$name}{wanted} = !%want || grep { $want{$_} } @chain;
}
my $us = 16 / $texW;
my $vs = 16 / $texH;
sub f { my $x = sprintf '%.4f', $_[0]; $x =~ s/\.?0+$//; $x = '0' if $x eq '-0'; return $x; }
sub uv { my ($u1, $v1, $u2, $v2) = @_; return sprintf '[%s, %s, %s, %s]', f($u1 * $us), f($v1 * $vs), f($u2 * $us), f($v2 * $vs); }

my @elements;
for my $name (@order) {
    my $p = $parts{$name};
    next unless $p->{wanted};
    my $es = $p->{es};
    for my $b (@{$p->{boxes}}) {
        my ($u, $v, $x, $y, $z, $w, $h, $d) = @$b;
        my ($X, $Y, $Z) = ($p->{ex} + $es * $x, $p->{ey} + $es * $y, $p->{ez} + $es * $z);
        my ($W, $H, $D) = ($es * $w, $es * $h, $es * $d);
        my @from = (8 - $sc * ($X + $W) + $sx, $y0 - $sc * ($Y + $H) + $sy, 8 + $sc * $Z + $sz);
        my @to = (8 - $sc * $X + $sx, $y0 - $sc * $Y + $sy, 8 + $sc * ($Z + $D) + $sz);
        my %faces = (
            east  => uv($u, $v + $d, $u + $d, $v + $d + $h),
            west  => uv($u + $d + $w, $v + $d, $u + 2 * $d + $w, $v + $d + $h),
            up    => uv($u + $d, $v, $u + $d + $w, $v + $d),
            down  => uv($u + $d + $w, $v + $d, $u + $d + 2 * $w, $v),
            north => uv($u + $d, $v + $d, $u + $d + $w, $v + $d + $h),
            south => uv($u + 2 * $d + $w, $v + $d, $u + 2 * $d + 2 * $w, $v + $d + $h),
        );
        # flat boxes (a 0 side) keep only the faces that have an area
        my %area = (north => $w * $h, south => $w * $h, east => $d * $h, west => $d * $h, up => $w * $d, down => $w * $d);
        my $faceJson = join ",\n", map { sprintf '        "%s": {"uv": %s, "texture": "#all"}', $_, $faces{$_} }
            grep { $area{$_} > 0 } qw(north east south west up down);
        my $rot = '';
        if ($p->{rx} != 0 || $p->{ry} != 0 || $p->{rz} != 0) {
            my $deg = 180 / 3.14159265358979;
            $rot = sprintf ",\n      \"rotation\": {\"origin\": [%s, %s, %s], \"x\": %s, \"y\": %s, \"z\": %s}",
                f(8 - $sc * $p->{ex} + $sx), f($y0 - $sc * $p->{ey} + $sy), f(8 + $sc * $p->{ez} + $sz),
                f(-$p->{rx} * $deg), f(-$p->{ry} * $deg), f($p->{rz} * $deg);
        }
        push @elements, sprintf "    {\n      \"from\": [%s, %s, %s],\n      \"to\": [%s, %s, %s]%s,\n      \"faces\": {\n%s\n      }\n    }",
            (map { f($_) } @from, @to), $rot, $faceJson;
    }
}

my $particle = $opt{particle} || $texture;
open my $o, '>', $out or die "$out: $!";
print $o "{\n  \"parent\": \"minecraft:block/block\",\n  \"textures\": {\n    \"particle\": \"$particle\",\n    \"all\": \"$texture\"\n  },\n";
print $o "  \"elements\": [\n", join(",\n", @elements), "\n  ]\n}\n";
close $o;
print scalar(@elements), " elements -> $out\n";
