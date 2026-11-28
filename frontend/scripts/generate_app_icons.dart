import 'dart:io';
import 'dart:math' as math;

import 'package:image/image.dart' as img;

// Run from frontend: dart run scripts/generate_app_icons.dart
// The supplied artwork has a white card and transparent rounded corners.
// Trim only the surrounding white/transparent margin, preserving the drawing.
void main() {
  final root = File.fromUri(Platform.script).parent.parent;
  final source = img.decodePng(
    File('${root.path}/assets/branding/logo-original.png').readAsBytesSync(),
  )!;
  var left = source.width;
  var top = source.height;
  var right = -1;
  var bottom = -1;
  for (final pixel in source) {
    if (pixel.a > 0 && (pixel.r < 245 || pixel.g < 245 || pixel.b < 245)) {
      left = math.min(left, pixel.x);
      top = math.min(top, pixel.y);
      right = math.max(right, pixel.x);
      bottom = math.max(bottom, pixel.y);
    }
  }
  if (right < left) throw StateError('No visible logo artwork found.');
  final drawing = img.copyCrop(
    source,
    x: left,
    y: top,
    width: right - left + 1,
    height: bottom - top + 1,
  );

  void writeIcon(String path, int size, double occupancy) {
    final canvas = img.Image(width: size, height: size, numChannels: 4);
    img.fill(canvas, color: img.ColorRgba8(255, 255, 255, 255));
    final scale = size * occupancy / math.max(drawing.width, drawing.height);
    final fitted = img.copyResize(
      drawing,
      width: (drawing.width * scale).round(),
      height: (drawing.height * scale).round(),
      interpolation: img.Interpolation.cubic,
    );
    img.compositeImage(
      canvas,
      fitted,
      dstX: (size - fitted.width) ~/ 2,
      dstY: (size - fitted.height) ~/ 2,
    );
    final file = File('${root.path}/$path');
    file.parent.createSync(recursive: true);
    file.writeAsBytesSync(img.encodePng(canvas));
  }

  const densities = {
    'mdpi': 1.0,
    'hdpi': 1.5,
    'xhdpi': 2.0,
    'xxhdpi': 3.0,
    'xxxhdpi': 4.0,
  };
  for (final entry in densities.entries) {
    final res = 'android/app/src/main/res';
    writeIcon(
      '$res/mipmap-${entry.key}/ic_launcher.png',
      (48 * entry.value).round(),
      .70,
    );
    // Entire drawing fits inside Android's central 66/108 safe zone.
    writeIcon(
      '$res/drawable-${entry.key}/ic_launcher_foreground.png',
      (108 * entry.value).round(),
      .56,
    );
  }
  writeIcon('assets/branding/launcher-icon.png', 512, .70);
  stdout.writeln('Generated Android legacy/adaptive icons and 512px artwork.');
}
