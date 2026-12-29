// Writes the launcher foreground and notification icon from public/logo.svg.
const fs = require('fs');
const path = require('path');
const { normalizePath } = require('./generate-icons.cjs');
const root = path.join(__dirname, '..');
const svg = fs.readFileSync(path.join(root, '../public/logo.svg'), 'utf8');
const d = normalizePath(/\sd="([^"]+)"/.exec(svg)[1], 1);
const vector = (dp, size, scale, color) => {
  const offset = (size - 200 * scale) / 2;
  return `<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="${dp}dp"
    android:height="${dp}dp"
    android:viewportWidth="${size}"
    android:viewportHeight="${size}">
    <group android:scaleX="${scale}" android:scaleY="${scale}" android:translateX="${offset}" android:translateY="${offset}">
        <path android:fillColor="${color}" android:fillType="evenOdd" android:pathData="${d}" />
    </group>
</vector>
`;
};
const res = name => path.join(root, 'app/src/main/res', name);
fs.writeFileSync(res('drawable/ic_launcher_foreground.xml'), vector(108, 108, 0.27, '#FFFAFAFA'));
fs.writeFileSync(res('drawable/ic_logo.xml'), vector(24, 200, 1, '#FFFFFFFF'));
