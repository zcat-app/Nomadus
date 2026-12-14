// Run in the document after the reader stylesheet has settled. No native JS bridge.
// Use a text range so the same words stay visible after a font or viewport change.
(saved => {
    const heading = document.querySelector('h1');
    const title = ((heading && heading.innerText) || document.title || '').trim().slice(0, 240);
    const blocks = Array.from(document.querySelectorAll('h1,h2,h3,h4,h5,h6,p,li,dt,dd,pre,blockquote,figcaption,td,th'));
    const visible = node => node.getClientRects().length && getComputedStyle(node).visibility !== 'hidden';
    const text = node => node.textContent.trim().replace(/\s+/g, ' ');
    const range = document.createRange();
    function point(node, index) {
        const walker = document.createTreeWalker(node, NodeFilter.SHOW_TEXT);
        let part;
        while ((part = walker.nextNode())) {
            if (index < part.length) {
                range.setStart(part, index);
                range.setEnd(part, index + 1);
                const rect = range.getBoundingClientRect();
                return rect.height ? rect.top : null;
            }
            index -= part.length;
        }
        return null;
    }
    function jump(y) {
        window.scrollTo({top: Math.max(0, y), behavior:'instant'});
        return true;
    }
    function imageSource(img) {
        const src = img.getAttribute('src');
        return src && src.length <= 1024 ? src : null;
    }
    function context(node) {
        const before = node.previousElementSibling, after = node.nextElementSibling;
        return [before ? text(before).slice(-72) : '', after ? text(after).slice(0, 72) : ''].join('\n');
    }
    if (saved) {
        if (saved.image) {
            const images = Array.from(document.images).filter(img => imageSource(img) === saved.image && visible(img));
            if (images.length !== 1) return false;
            const rect = images[0].getBoundingClientRect();
            return jump(scrollY + rect.top + rect.height * saved.fraction);
        }
        if (saved.start) return jump(0);
        // A changed document is safe only when the passage still identifies one place.
        if (!saved.quote) return false;
        let matches = blocks.filter(b => b.tagName === saved.tag && visible(b) &&
            b.textContent.slice(saved.from, saved.from + saved.quote.length) === saved.quote);
        // Deleting one of two identical passages must not make its sibling a valid target.
        if (saved.ambiguous || matches.length > 1) matches = matches.filter(b => context(b) === saved.context);
        if (matches.length !== 1) return false;
        const top = point(matches[0], saved.index);
        if (top == null) return false;
        return jump(scrollY + top - Math.min(saved.top, innerHeight / 3));
    }
    if (scrollY <= 1) return [title, '', {start:true}];
    // Large illustrations can occupy the entire viewport. Never apply their
    // pixel offset to an unrelated image after an update.
    for (const img of document.images) {
        const rect = img.getBoundingClientRect();
        if (rect.top <= 0 && rect.bottom >= innerHeight / 2 && visible(img) && imageSource(img))
            return [title, img.alt.slice(0, 60), {image:imageSource(img), fraction:-rect.top / rect.height}];
    }
    let best, distance = Infinity;
    for (const block of blocks) {
        const rect = block.getBoundingClientRect();
        if (rect.bottom <= 0 || rect.top >= innerHeight || !visible(block) || !text(block)) continue;
        const proximity = rect.top <= 0 && rect.bottom > 32 ? 0 : Math.abs(rect.top);
        if (proximity < distance || (proximity === distance && best && best.contains(block))) {
            best = block;
            distance = proximity;
        }
    }
    // A long paragraph can span the whole screen. Find its first visible character.
    if (!best) return [title, '', {unavailable:true}];
    const raw = best.textContent;
    let lo = 0, hi = raw.length - 1;
    while (lo < hi) {
        const mid = (lo + hi) >> 1;
        if (point(best, mid) < 0) lo = mid + 1;
        else hi = mid;
    }
    const top = point(best, lo);
    if (top == null) return [title, '', {unavailable:true}];
    const from = Math.max(0, lo - 48);
    // The card names the section, independently of the unmodified range used for restoration.
    function readable(node) {
        const copy = node.cloneNode(true);
        copy.querySelectorAll('.mw-editsection,.reference,.mw-cite-backlink,a[href*="#cite_note"],a[href*="action=edit"],[hidden]')
            .forEach(item => item.remove());
        const value = text(copy).replace(/\[(?:\d+|edit|upravit)\]/gi, '').trim();
        return value.toLowerCase() === title.toLowerCase() ? '' : value;
    }
    function passageLabel() {
        const current = readable(best);
        if (best.matches('h1,h2,h3,h4,h5,h6')) return current;
        const list = best.closest('li,dt');
        if (list) {
            const lead = readable(list).split(/\s+[–—-]\s+|:\s+/, 1)[0].trim();
            if (lead && lead.length <= 60 && lead.toLowerCase() !== title.toLowerCase()) return lead;
        }
        for (let i = blocks.indexOf(best) - 1; i >= 0; i--) {
            const block = blocks[i];
            if (block.matches('h2,h3,h4,h5,h6') && visible(block)) {
                const section = readable(block);
                if (section) return section;
            }
        }
        return current.split(/\s+[–—-]\s+/, 1)[0];
    }
    const quote = raw.slice(from, lo + 112);
    const ambiguous = blocks.some(b => b !== best && b.tagName === best.tagName &&
        b.textContent.slice(from, from + quote.length) === quote && visible(b));
    return [title, passageLabel().slice(0, 60), {
        tag:best.tagName, index:lo, top, from, quote, ambiguous, context:context(best)
    }];
})
