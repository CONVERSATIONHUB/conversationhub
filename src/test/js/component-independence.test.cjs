const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const test = require('node:test');
const vm = require('node:vm');

class FakeOption {
    constructor(text, value) {
        this.textContent = text;
        this.value = value;
    }
}

class FakeSelect {
    constructor(container, placeholder) {
        this.container = container;
        this.options = [new FakeOption(placeholder, '')];
        this.value = '';
        this.disabled = false;
        this.handlers = new Map();
    }

    closest(selector) {
        if (selector === '[data-tz-location]') return this.container?.locationFieldset ? this.container : null;
        if (selector === 'form') return this.container || null;
        return null;
    }

    querySelector() { return null; }
    add(option) { this.options.push(option); }
    replaceChildren(...options) { this.options = options.flat(); this.value = ''; }
    addEventListener(type, handler) { this.handlers.set(type, handler); }
    dispatch(type) { this.handlers.get(type)?.({ currentTarget: this }); }
}

function locationPair(placeholder, { locationFieldset = false, district = true } = {}) {
    const container = {
        locationFieldset,
        querySelector(selector) {
            if (selector === '[data-tz-district]') return this.districtSelect || null;
            if (selector === '[data-tz-location-value]') return null;
            return null;
        }
    };
    const region = new FakeSelect(container, placeholder);
    if (district) container.districtSelect = new FakeSelect(container, 'Choose a region first');
    return { region, district: container.districtSelect };
}

test('location selectors update only their paired district controls', () => {
    const first = locationPair('Choose a region');
    const second = locationPair('Choose a region');
    const unrelated = locationPair('Choose a region', { district: false });
    const source = fs.readFileSync(path.join(__dirname, '../../main/resources/static/js/tanzania-location-select.js'), 'utf8');
    const context = {
        document: { querySelectorAll: () => [first.region, second.region, unrelated.region] },
        Option: FakeOption
    };
    vm.runInNewContext(source, context, { filename: 'tanzania-location-select.js' });

    first.region.value = 'Arusha';
    first.region.dispatch('change');
    assert.ok(first.district.options.some(option => option.value === 'Monduli'));
    assert.equal(second.district.options.length, 1);

    second.region.value = 'Dar es Salaam';
    second.region.dispatch('change');
    assert.ok(second.district.options.some(option => option.value === 'Kinondoni'));
    assert.ok(first.district.options.some(option => option.value === 'Monduli'));

    unrelated.region.value = 'Dodoma';
    unrelated.region.dispatch('change');
    assert.ok(first.district.options.some(option => option.value === 'Monduli'));
    assert.ok(second.district.options.some(option => option.value === 'Kinondoni'));
});

test('new provider offerings are created active so public profiles can show them', () => {
    const source = fs.readFileSync(path.join(__dirname, '../../main/resources/static/js/provider-dashboard.js'), 'utf8');
    assert.match(source, /active:\s*true/);
});
