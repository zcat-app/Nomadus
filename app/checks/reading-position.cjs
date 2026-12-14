// Exercise the APK's actual anchor script with a browser layout engine, entirely offline.
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const {firefox} = require('playwright');
const script = fs.readFileSync(path.join(__dirname, '../src/main/assets/reading-position.js'), 'utf8');

(async () => {
    const browser = await firefox.launch({executablePath: process.env.FIREFOX});
    try {
        const page = await browser.newPage({offline: true, viewport: {width: 360, height: 640}});
        const anchor = (value = null) => page.evaluate(script + '(' + JSON.stringify(value) + ')');
        const paragraphs = Array.from({length: 50}, (_, i) =>
            '<p>Paragraph ' + i + ': a passage with <a>links</a> and enough words to reflow on a narrow phone.</p>').join('');
        await page.setContent('<h1>Water</h1>' + paragraphs + '<p id="target"><a>Artesian water</a> – water from an aquifer</p>' + paragraphs);
        const first = await anchor();
        assert.equal(first[0], 'Water');
        assert.equal(first[2].start, true);
        const target = page.locator('#target');
        await target.evaluate(node => node.scrollIntoView());
        const [, label, saved] = await anchor();
        assert.equal(label, 'Artesian water');
        assert(await anchor(first[2]));
        assert.equal(await page.evaluate(() => scrollY), 0);
        await page.setViewportSize({width: 320, height: 600});
        await page.addStyleTag({content:'body {font-size: 30px}'});
        await target.evaluate(node => node.insertAdjacentHTML('beforebegin', '<p>New revision</p>'));
        assert(await anchor(saved));
        assert(Math.abs((await target.boundingBox()).y) < 4);
        await target.evaluate(node => node.insertAdjacentHTML('afterend', node.outerHTML));
        assert.equal(await anchor(saved), false, 'ambiguous quote');
        await page.locator('#target').evaluateAll(nodes => nodes.forEach(node => node.remove()));
        assert.equal(await anchor(saved), false, 'missing quote');
        await page.setContent('<h1>Bottled water</h1>' + paragraphs +
            '<h2>History<span class="mw-editsection"><a>[edit]</a></span></h2>' +
            '<p id="history">The first report<sup class="reference"><a>[1]</a></sup> described <a>spa water</a>. ' +
            Array.from({length: 250}, (_, i) => 'word' + i).join(' ') + '</p>' +
            '<h2>Types</h2><ul><li id="lead"><a>Artesian water</a> – water from an aquifer</li></ul>' +
            '<h2 id="repeated">Bottled water</h2>' + paragraphs);
        await page.locator('#history').evaluate(node => { node.scrollIntoView(); scrollBy(0, 115); });
        const stop = await page.evaluate(() => scrollY);
        const [, section, historyAnchor] = await anchor();
        assert.equal(section, 'History');
        await page.evaluate(() => scrollTo(0, 0));
        assert(await anchor(historyAnchor));
        assert(Math.abs(await page.evaluate(() => scrollY) - stop) < 3, 'restore same lines in History');
        await page.locator('#lead').evaluate(node => node.scrollIntoView());
        assert.equal((await anchor())[1], 'Artesian water');
        await page.locator('#repeated').evaluate(node => node.scrollIntoView());
        assert.notEqual((await anchor())[1], 'Bottled water');
        await page.setContent('<p>' + Array.from({length: 600}, (_, i) => 'word' + i).join(' ') + '</p>');
        await page.evaluate(() => window.scrollTo(0, 1300));
        const long = (await anchor())[2];
        assert(long.index > 0);
        await page.evaluate(() => window.scrollTo(0, 0));
        assert(await anchor(long));
        assert(Math.abs(await page.evaluate(() => scrollY) - 1300) < 3);
        const city = name => '<section id="' + name + '"><h2>' + name + '</h2><p>Population</p>' +
            '<p>Data for ' + name + '</p></section>';
        await page.setContent(paragraphs + city('London') + city('Prague') + paragraphs);
        await page.locator('#London p').first().evaluate(node => node.scrollIntoView());
        const population = (await anchor())[2];
        assert.equal(population.quote, 'Population');
        assert(await anchor(population), 'resolve a repeated quote in the original section');
        await page.locator('#London').evaluate(node => node.remove());
        assert.equal(await anchor(population), false, 'a sole remaining Prague match cannot replace London');
        await page.setContent('<img alt="Mountain" src="spring.jpg" style="width:95%;height:1600px">');
        await page.evaluate(() => window.scrollTo(0, 400));
        const image = (await anchor())[2];
        assert.equal(image.image, 'spring.jpg');
        await page.evaluate(() => window.scrollTo(0, 0));
        assert(await anchor(image));
        assert(Math.abs(await page.evaluate(() => scrollY) - 400) < 3);
        await page.locator('img').evaluate(node => node.src = 'different.jpg');
        assert.equal(await anchor(image), false);
        console.log('PASS: deleted duplicate, History label and lines, list lead, repeated title, image position, changed image, start, reflow, edited document, ambiguous/missing passage, deep paragraph');
    } finally { await browser.close(); }
})();
