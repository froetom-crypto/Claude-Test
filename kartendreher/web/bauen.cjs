// Setzt die Kartenliste in die Vorlage ein: node web/bauen.cjs → web/index.html
const fs = require('fs'), p = require('path');
const cards = JSON.stringify(JSON.parse(fs.readFileSync(p.join(__dirname, '../app/src/main/assets/karten-de.json'), 'utf8'))).replace(/</g, '\\u003c');
fs.writeFileSync(p.join(__dirname, 'index.html'), fs.readFileSync(p.join(__dirname, 'vorlage.html'), 'utf8').replace('/*KARTEN*/{}', () => cards));
