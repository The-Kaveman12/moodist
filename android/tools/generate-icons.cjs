// Converts the react-icons used by the web app into Android vector drawables.
// Usage: node tools/generate-icons.cjs <path to node_modules/react-icons>
// Only needed when an icon is added; the generated XML is committed.
const fs = require('fs');
const path = require('path');

const lib = path.resolve(process.argv[2] || '../node_modules/react-icons');
const out = path.join(__dirname, '../app/src/main/res/drawable');
const iconSets = [
  // Icons for sounds: "<drawable>": "<react-icon>"
  {
    river: 'BiWater', waves: 'FaWater', fire: 'BsFire', wind: 'FaWind', tree: 'BiSolidTree',
    waterfall: 'GiWaterfall', snowflake: 'FaRegSnowflake', leaf: 'FaLeaf', stones: 'GiStonePile',
    droplet: 'BsFillDropletFill', jungle: 'FaTree', rain: 'BsFillCloudRainFill',
    rain_heavy: 'BsFillCloudRainHeavyFill', thunder: 'MdOutlineThunderstorm', window: 'GiWindow',
    car: 'FaCarSide', umbrella: 'BsUmbrellaFill', tent: 'PiTentFill', bird: 'PiBirdFill',
    seagull: 'GiSeagull', cricket: 'GiCricket', wolf: 'GiWolfHead', owl: 'GiOwl', frog: 'FaFrog',
    dog_bark: 'PiDogBold', dog: 'FaDog', horse: 'FaHorseHead', cat: 'FaCat', crow: 'FaCrow',
    whale: 'GiWhaleTail', beehive: 'GiTreeBeehive', woodpecker: 'GiEgyptianBird', chicken: 'GiChicken',
    cow: 'GiCow', sheep: 'GiSheep', highway: 'PiRoadHorizonFill', road: 'FaRoad', siren: 'PiSirenBold',
    soundwave: 'BsSoundwave', people: 'BsPeopleFill', traffic: 'BiSolidTraffic', sparkle: 'RiSparkling2Fill',
    city: 'FaCity', coffee: 'BiSolidCoffeeAlt', plane: 'BiSolidPlaneAlt', church: 'FaChurch',
    temple: 'MdTempleBuddhist', construction: 'MdConstruction', scuba: 'TbScubaMask', beer: 'TbBeerFilled',
    village: 'GiVillage', subway: 'FaSubway', office: 'HiOfficeBuilding', basket: 'FaShoppingBasket',
    carousel: 'GiCarousel', experiment: 'AiFillExperiment', dryer: 'BiSolidDryer', restaurant: 'IoRestaurant',
    book: 'FaBookOpen', pin: 'MdLocationPin', train: 'BiSolidTrain', submarine: 'GiSubmarine',
    sailboat: 'GiSailboat', rowboat: 'TbSailboat', keyboard: 'BsFillKeyboardFill', typewriter: 'FaKeyboard',
    paper: 'RiFilePaper2Fill', clock: 'FaClock', chimes: 'GiWindchimes', bowl: 'TbBowlFilled', fan: 'FaFan',
    projector: 'GiFilmProjector', water_drop: 'MdWaterDrop', bubbles: 'RiBubbleChartFill', radio: 'MdRadio',
    morse: 'IoIosRadio', washing_machine: 'GiWashingMachine', vinyl: 'PiVinylRecord', wiper: 'TbWiper',
    toy: 'MdSmartToy', noise: 'GiSoundWaves',
  },
  // Icons for the interface
  {
    play: 'BiPlay', pause: 'BiPause', save: 'BiSave', trash: 'BiTrash', undo: 'BiUndo', search: 'BiSearch',
    check: 'BiCheck', heart: 'BiHeart', heart_filled: 'BiSolidHeart', shuffle: 'BiShuffle', swell: 'TbWaveSine',
    menu: 'IoMenu', close: 'IoClose', playlist: 'RiPlayListFill', headphones: 'FaHeadphonesAlt',
    flower: 'IoMdFlower', timer: 'MdOutlineTimer', coffee_cup: 'SiBuymeacoffee', clock_up: 'TbClockUp',
    music: 'IoIosMusicalNote', notes: 'MdNotes', pomodoro: 'MdOutlineAvTimer', radio_tower: 'LuRadioTower',
    settings: 'IoSettingsSharp', share: 'IoShareSocialSharp', command: 'MdKeyboardCommandKey',
    moon: 'IoMoonSharp', code: 'LuCodeXml', sun: 'LuSun', theme_dark: 'LuMoon', theme_system: 'LuSmartphone',
    task: 'MdTaskAlt', copy: 'LuCopy', download: 'LuDownload', chevron_down: 'LuChevronDown',
    external: 'LuExternalLink', arrow_up: 'BiUpArrowAlt', info: 'LuInfo',
  },
];

const packages = ['fa', 'bi', 'bs', 'gi', 'md', 'pi', 'ri', 'tb', 'hi', 'ai', 'io', 'io5', 'lu', 'si'];
function find(name) {
  for (const p of packages) {
    const icon = require(path.join(lib, p))[name];
    if (icon) return icon;
  }
  throw new Error(`Missing icon ${name}`);
}
function treeOf(name) {
  const source = find(name).toString();
  const json = source.slice(source.indexOf('(', source.indexOf('GenIcon')) + 1, source.lastIndexOf(')(props)'));
  return JSON.parse(json);
}

const counts = { m: 2, l: 2, h: 1, v: 1, c: 6, s: 4, q: 4, t: 2, a: 7, z: 0 };
/** Re-emits path data with explicit separators: Android can't parse compact arc flags such as "01.5". */
function normalizePath(d, decimals) {
  let i = 0;
  const parts = [];
  const skip = () => { while (i < d.length && /[\s,]/.test(d[i])) i++; };
  const number = () => {
    skip();
    const m = /^[+-]?(\d+\.?\d*|\.\d+)(e[+-]?\d+)?/i.exec(d.slice(i));
    if (!m) throw new Error(`Bad path at ${i}: ${d.slice(i, i + 20)}`);
    i += m[0].length;
    return String(+Number(m[0]).toFixed(decimals));
  };
  const flag = () => { skip(); return d[i++]; };
  let cmd = '';
  while (skip(), i < d.length) {
    if (/[a-z]/i.test(d[i])) cmd = d[i++];
    const lower = cmd.toLowerCase();
    if (lower === 'z') { parts.push(cmd); cmd = ''; continue; }
    if (!(lower in counts)) throw new Error(`Bad command "${cmd}"`);
    const args = [];
    for (let n = 0; n < counts[lower]; n++) args.push(lower === 'a' && (n === 3 || n === 4) ? flag() : number());
    parts.push(cmd + args.join(','));
    if (cmd === 'M') cmd = 'L';
    if (cmd === 'm') cmd = 'l';
  }
  return parts.join(' ');
}
function shapeToPath({ tag, attr: a }) {
  const n = k => Number(a[k] || 0);
  const ellipse = (cx, cy, rx, ry) => `M${cx - rx},${cy}a${rx},${ry} 0 1,0 ${rx * 2},0a${rx},${ry} 0 1,0 ${-rx * 2},0z`;
  switch (tag) {
    case 'path': return a.d;
    case 'circle': return ellipse(n('cx'), n('cy'), n('r'), n('r'));
    case 'ellipse': return ellipse(n('cx'), n('cy'), n('rx'), n('ry'));
    case 'line': return `M${n('x1')},${n('y1')}L${n('x2')},${n('y2')}`;
    case 'polyline': return `M${a.points}`;
    case 'polygon': return `M${a.points}z`;
    case 'rect': {
      const [x, y, w, h] = ['x', 'y', 'width', 'height'].map(n);
      const r = Math.min(Number(a.rx || a.ry || 0), w / 2, h / 2);
      if (!r) return `M${x},${y}h${w}v${h}h${-w}z`;
      return `M${x + r},${y}h${w - 2 * r}a${r},${r} 0 0,1 ${r},${r}v${h - 2 * r}a${r},${r} 0 0,1 ${-r},${r}h${-(w - 2 * r)}a${r},${r} 0 0,1 ${-r},${-r}v${-(h - 2 * r)}a${r},${r} 0 0,1 ${r},${-r}z`;
    }
    default: throw new Error(`Unsupported tag ${tag}`);
  }
}
function convert(name) {
  const tree = treeOf(name);
  const [vx, vy, vw, vh] = tree.attr.viewBox.split(/\s+/).map(Number);
  const paths = [];
  // Finer detail than a few thousandths of the icon can't be seen, and long paths are slow to load.
  const decimals = Math.max(0, Math.round(Math.log10(5000 / Math.max(vw, vh))));
  const walk = (node, inherited) => {
    const attr = { ...inherited, ...node.attr };
    if (node.tag === 'svg' || node.tag === 'g') { (node.child || []).forEach(c => walk(c, attr)); return; }
    const own = { ...attr };
    if (own.transform) throw new Error(`${name}: transform`);
    // Some outline icons get their stroke from a stylesheet, and only carry its width.
    const stroke = own.stroke ? own.stroke !== 'none' : own.fill === 'none' && !!own.strokeWidth;
    const fill = own.fill !== 'none';
    if (!stroke && !fill) return;
    const lines = [`        android:pathData="${normalizePath(shapeToPath({ tag: node.tag, attr: own }), decimals)}"`];
    if (fill) lines.push('        android:fillColor="#FFFFFFFF"');
    if (own.fillRule === 'evenodd') lines.push('        android:fillType="evenOdd"');
    if (own.opacity || own.fillOpacity) lines.push(`        android:fillAlpha="${own.opacity || own.fillOpacity}"`);
    if (stroke) {
      lines.push('        android:strokeColor="#FFFFFFFF"', `        android:strokeWidth="${own.strokeWidth || 1}"`);
      if (own.strokeLinecap) lines.push(`        android:strokeLineCap="${own.strokeLinecap}"`);
      if (own.strokeLinejoin) lines.push(`        android:strokeLineJoin="${own.strokeLinejoin}"`);
    }
    paths.push(`    <path\n${lines.join('\n')} />`);
  };
  walk(tree, {});
  if (!paths.length) throw new Error(`${name} is empty`);
  const size = Math.max(vw, vh);
  const dx = (size - vw) / 2 - vx;
  const dy = (size - vh) / 2 - vy;
  let body = paths.join('\n');
  if (dx || dy) body = `    <group android:translateX="${dx}" android:translateY="${dy}">\n${body}\n    </group>`;
  return `<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp"
    android:height="24dp"
    android:viewportWidth="${size}"
    android:viewportHeight="${size}">
${body}
</vector>
`;
}

module.exports = { normalizePath };
if (require.main !== module) return;

fs.mkdirSync(out, { recursive: true });
let failed = 0;
for (const icons of iconSets) {
  for (const [file, name] of Object.entries(icons)) {
    try {
      fs.writeFileSync(path.join(out, `ic_${file}.xml`), convert(name));
    } catch (error) { failed++; console.error(`${file}: ${error.message}`); }
  }
}
process.exit(failed ? 1 : 0);
