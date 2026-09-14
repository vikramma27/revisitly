const { getDefaultConfig } = require('expo/metro-config');

const config = getDefaultConfig(__dirname);

// expo-sqlite web support ships a .wasm asset that Metro must treat as an asset.
config.resolver.assetExts.push('wasm');

module.exports = config;
