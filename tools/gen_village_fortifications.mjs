import { writeStructureTemplate } from './structure_nbt.mjs';

// ComponentVillageKeep and ComponentVillageWatchTower, local coordinates from 1.7.10.
const stair = facing => ({ facing, half: 'bottom', shape: 'straight', waterlogged: 'false' });
function structure(name, size, entrance, guards, build) {
    const palette = [], indices = new Map(), blocks = new Map();
    function place(x, y, z, name, properties, nbt) {
        if ([x,y,z].some((v,i) => v < 0 || v >= size[i])) return;
        const state = { Name: 'minecraft:' + name, ...(properties ? { Properties: properties } : {}) };
        const key = JSON.stringify(state);
        if (!indices.has(key)) { indices.set(key, palette.length); palette.push(state); }
        const pos = [x,y,z];
        blocks.set(pos.join(','), { pos, state: indices.get(key), ...(nbt ? { nbt } : {}) });
    }
    function fill(x0,y0,z0,x1,y1,z1,name) {
        for (let x=x0;x<=x1;x++) for (let y=y0;y<=y1;y++) for (let z=z0;z<=z1;z++) place(x,y,z,name);
    }
    function box(x,y,z,w,h,d,name) { fill(x,y,z,x+w-1,y+h-1,z+d-1,name); }
    function chest(x,y,z) { place(x,y,z,'chest',{facing:'north',type:'single',waterlogged:'false'}, {id:'minecraft:chest', LootTable:'witchery:chests/'+name}); }
    function ladder(x,y,z) { place(x,y,z,'ladder',{facing:'south',waterlogged:'false'}); }
    build({place,fill,box,chest,ladder});
    place(entrance,0,0,'jigsaw',{orientation:'north_up'}, {id:'minecraft:jigsaw',name:'minecraft:building_entrance',target:'minecraft:building_entrance',pool:'minecraft:empty',joint:'aligned',final_state:'minecraft:cobblestone_stairs[facing=south,half=bottom,shape=straight,waterlogged=false]'});
    const entities = guards.map(([x,y,z]) => ({ pos:[x+0.5,y,z+0.5], blockPos:[x,y,z], nbt:{id:'witchery:villageguard',PersistenceRequired:true} }));
    writeStructureTemplate('village/'+name,{DataVersion:4903,size,palette,blocks:[...blocks.values()],entities});
}

structure('keep',[16,26,16],8,[[7,1,7],[8,1,7],[7,1,8],[8,1,8],[5,10,4],[13,10,4]],({place,fill,box,chest,ladder}) => {
    function frontTower(offset,flip) {
        box(3+offset,0,1,3,11,1,'cobblestone'); box(3+offset,0,5,3,11,1,'cobblestone');
        box(2+offset,0,2,1,11,3,'cobblestone'); box(6+offset,0,2,1,11,3,'cobblestone');
        box(3+offset,0,2,3,1,3,'cobblestone'); box(2+offset,4,1,5,1,5,'cobblestone'); box(2+offset,9,1,5,1,5,'cobblestone');
        for (const [x,z] of [[4,1],[4,5],[2,3],[6,3]]) place(x+offset,11,z,'cobblestone');
        box(4+offset,1,1,1,3,1,'oak_log'); box(2+offset+flip,1,3,1,3,1,'oak_log');
        box(4+offset,6,1,1,2,1,'iron_bars'); box(2+offset+flip,6,3,1,2,1,'iron_bars');
        place(4+offset,7,5,'oak_log',{axis:'x'}); place(6+offset-flip,7,3,'oak_log',{axis:'z'});
        box(4+offset,5,5,1,2,1,'air'); box(4+offset,1,5,1,2,1,'air'); box(6+offset-flip,5,3,1,2,1,'air');
        for(let y=1;y<=9;y++) ladder(3+offset,y,2);
        place(3+offset,2,4,'torch'); place(3+offset,6,4,'torch');
    }
    fill(1,1,0,14,25,14,'air');
    fill(1,0,1,14,0,14,'cobblestone');
    frontTower(0,0); frontTower(8,4);
    box(7,4,3,3,1,2,'cobblestone'); box(7,5,2,3,1,1,'cobblestone'); place(8,6,2,'cobblestone');
    for(let x=7;x<=9;x++) place(x,4,2,'oak_log',{axis:'x'});
    box(7,3,3,3,1,1,'oak_fence');
    for(const [x,z] of [[7,2],[7,4],[9,2],[9,4]]) place(x,3,z,'blue_wool');
    for(let x=7;x<=9;x++){place(x,0,1,'cobblestone_stairs',stair('south'));place(x,0,4,'cobblestone_stairs',stair('north'));}
    // Rear western tower, three usable storeys and battlements.
    box(2,0,9,4,16,1,'cobblestone'); box(2,0,14,4,16,1,'cobblestone');
    box(1,0,10,1,16,4,'cobblestone'); box(6,0,10,1,16,4,'cobblestone');
    for(const y of [4,9,14]) box(1,y,9,6,1,6,'cobblestone');
    for(const z of [9,14]) box(3,16,z,2,1,1,'cobblestone');
    for(const x of [1,6]) box(x,16,11,1,1,2,'cobblestone');
    box(3,1,14,2,3,1,'oak_log'); box(1,1,11,1,3,2,'oak_log');
    for(const y of [6,11]) for(const z of [9,14]) box(3,y,z,2,2,1,'iron_bars');
    for(const y of [6,11]) for(const x of [1,6]) box(x,y,11,1,2,2,'iron_bars');
    for(const y of [1,5]) {box(4,y,9,1,2,1,'air');box(6,y,11,1,2,1,'air');}
    place(4,7,9,'oak_log',{axis:'x'}); place(6,7,11,'oak_log',{axis:'z'});
    for(let y=1;y<=14;y++) ladder(2,y,10);
    for(const y of [2,6,11]) place(2,y,13,'torch');
    // Rear eastern tower with the chest in its covered upper floor.
    box(11,0,9,3,19,1,'cobblestone');box(11,0,13,3,19,1,'cobblestone');
    box(10,0,10,1,19,3,'cobblestone');box(14,0,10,1,19,3,'cobblestone');
    for(const y of [4,9,14,19]) box(10,y,9,5,1,5,'cobblestone');
    box(12,1,13,1,3,1,'oak_log');box(14,1,11,1,3,1,'oak_log');
    for(const y of [6,11,16]) {for(const z of [9,13]) box(12,y,z,1,2,1,'iron_bars');for(const x of [10,14]) box(x,y,11,1,2,1,'iron_bars');}
    for(const y of [1,5]) {box(12,y,9,1,2,1,'air');box(10,y,11,1,2,1,'air');}
    place(12,7,9,'oak_log',{axis:'x'});place(10,7,11,'oak_log',{axis:'z'});
    // The original ladder stopped at 14. Continue through the fourth storey to the chest.
    for(let y=1;y<=19;y++) ladder(11,y,10);
    for(const y of [2,6,11,16]) place(11,y,12,'torch');
    box(10,20,9,5,2,5,'oak_planks');box(11,22,10,3,2,3,'oak_planks');box(12,24,11,1,2,1,'oak_planks');box(11,20,10,3,2,3,'air');
    for(const [radius,y] of [[3,20],[2,22],[1,24]]) {
        for(let x=12-radius;x<=12+radius;x++){place(x,y,11-radius,'oak_stairs',stair('south'));place(x,y,11+radius,'oak_stairs',stair('north'));}
        for(let z=12-radius;z<11+radius;z++){place(12-radius,y,z,'oak_stairs',stair('east'));place(12+radius,y,z,'oak_stairs',stair('west'));}
    }
    // Connect the four towers by the original short gate walls.
    box(7,4,11,3,1,1,'cobblestone');box(7,1,12,3,5,1,'cobblestone');place(8,6,12,'cobblestone');
    for(const x of [7,9]) {box(x,1,12,1,4,1,'oak_log');place(x,3,11,'blue_wool');}
    place(8,2,11,'torch');
    for(const [x,inner] of [[3,4],[13,12]]) {
        box(inner,4,6,1,1,3,'cobblestone');box(x,1,6,1,5,3,'cobblestone');place(x,6,7,'cobblestone');
        for(const z of [6,8]) {box(x,1,z,1,4,1,'oak_log');place(inner,3,z,'blue_wool');}
        place(inner,2,7,'torch');
    }
    chest(13,20,12);
});

structure('tower',[8,23,8],4,[[3,16,3],[5,16,3],[3,16,5],[5,16,5]],({place,fill,box,chest,ladder}) => {
    fill(1,1,0,7,22,7,'air');
    fill(1,0,1,7,0,7,'cobblestone');
    fill(2,0,2,6,17,6,'cobblestone');
    fill(3,1,3,5,17,5,'air');
    for(const y of [9,12,15]) fill(3,y,3,5,y,5,'cobblestone');
    for(const [x,z] of [[2,2],[6,2],[6,6],[2,6]]) fill(x,6,z,x,14,z,'air');
    for(const [x,z] of [[4,2],[4,6],[6,4],[2,4]]) fill(x,6,z,x,12,z,'air');
    for(const [x,z] of [[4,1],[4,7],[1,4],[7,4]]) {
        if(x===4) fill(3,0,z,5,4,z,'cobblestone');else fill(x,0,3,x,4,5,'cobblestone');
        fill(x,1,z,x,3,z,'air');
        const innerX=x===1?2:x===7?6:x, innerZ=z===1?2:z===7?6:z;
        fill(innerX,1,innerZ,innerX,3,innerZ,'air');
        if(x===4) fill(3,15,z,5,16,z,'cobblestone');else fill(x,15,3,x,16,5,'cobblestone');
        fill(x,14,z,x,17,z,'cobblestone');
    }
    for(const y of [16,17]) {fill(2,y,3,6,y,5,'air');fill(3,y,2,5,y,6,'air');}
    // An uninterrupted supported ladder reaches both the chest and lookout.
    fill(3,1,2,3,3,2,'air');
    fill(4,1,3,4,15,3,'cobblestone');
    for(let y=1;y<=15;y++) ladder(4,y,4);
    for(const [x,y,z] of [[3,2,4],[5,2,4],[3,14,4],[4,16,3]]) place(x,y,z,'torch');
    fill(2,15,2,6,15,6,'cobblestone');
    ladder(4,15,4);
    for (let x=2;x<=6;x++) for(const z of [2,6]) place(x,16,z,'oak_fence');
    for (let z=3;z<=5;z++) for(const x of [2,6]) place(x,16,z,'oak_fence');
    for(const [x,z] of [[2,2],[2,6],[6,2],[6,6]]) place(x,18,z,'oak_fence');
    fill(2,19,2,6,19,6,'oak_planks');fill(3,20,3,5,20,5,'oak_planks');
    for(const [radius,y] of [[3,19],[2,20],[1,21]]) {
        for(let x=5-radius;x<=3+radius;x++){place(x,y,4-radius,'oak_stairs',stair('south'));place(x,y,4+radius,'oak_stairs',stair('north'));}
        for(let z=5-radius;z<=3+radius;z++){place(4-radius,y,z,'oak_stairs',stair('east'));place(4+radius,y,z,'oak_stairs',stair('west'));}
    }
    place(4,22,4,'oak_fence');
    chest(5,13,5);
});
