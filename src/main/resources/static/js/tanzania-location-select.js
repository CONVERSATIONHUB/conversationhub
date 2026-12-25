(() => {
  // Administrative districts/councils grouped by their parent region.
  const districtsByRegion = {
    Arusha: ['Monduli', 'Meru', 'Arusha Urban', 'Karatu', 'Ngorongoro', 'Arusha', 'Longido'],
    Dodoma: ['Kondoa', 'Mpwapwa', 'Kongwa', 'Chamwino', 'Dodoma Urban', 'Bahi', 'Chemba'],
    Geita: ['Geita', "Nyang'hwale", 'Mbogwe', 'Bukombe', 'Chato'],
    Iringa: ['Iringa', 'Mufindi', 'Iringa Urban', 'Kilolo', 'Mafinga Township Authority'],
    Kagera: ['Karagwe', 'Bukoba', 'Muleba', 'Biharamulo', 'Ngara', 'Bukoba Urban', 'Missenyi', 'Kyerwa'],
    Katavi: ['Mpanda Urban', 'Mpanda', 'Mlele'],
    Kigoma: ['Buhigwe', 'Kakonko', 'Kasulu District', 'Kasulu Town', 'Kibondo', 'Kigoma District', 'Kigoma-Ujiji', 'Uvinza'],
    Kilimanjaro: ['Hai', 'Moshi District', 'Moshi Municipal', 'Mwanga', 'Rombo', 'Same', 'Siha'],
    Lindi: ['Kilwa', 'Lindi', 'Nachingwea', 'Liwale', 'Ruangwa', 'Lindi Urban'],
    Manyara: ['Babati', 'Hanang', 'Mbulu', 'Simanjiro', 'Kiteto', 'Babati Urban'],
    Mara: ['Tarime', 'Serengeti', 'Musoma', 'Bunda', 'Rorya', 'Butiama', 'Musoma Urban'],
    Mbeya: ['Chunya', 'Mbeya', 'Kyela', 'Rungwe', 'Mbarali', 'Mbeya Urban'],
    Morogoro: ['Kilosa', 'Morogoro', 'Kilombero', 'Ulanga', 'Morogoro Urban', 'Mvomero', 'Gairo'],
    Mtwara: ['Mtwara', 'Newala', 'Masasi', 'Tandahimba', 'Mtwara Urban', 'Nanyumbu', 'Masasi Township Authority'],
    Mwanza: ['Ukerewe', 'Magu', 'Nyamagana', 'Kwimba', 'Sengerema', 'Ilemela', 'Misungwi'],
    Njombe: ['Njombe Urban', "Wanging'ombe", 'Makete', 'Njombe', 'Ludewa', 'Makambako Township Authority'],
    Pwani: ['Bagamoyo', 'Kibaha', 'Kisarawe', 'Mkuranga', 'Rufiji', 'Mafia', 'Kibaha Urban'],
    Rukwa: ['Kalambo', 'Sumbawanga', 'Nkasi', 'Sumbawanga Urban'],
    Ruvuma: ['Tunduru', 'Songea', 'Mbinga', 'Songea Urban', 'Namtumbo', 'Nyasa'],
    Shinyanga: ['Shinyanga Urban', 'Kishapu', 'Shinyanga', 'Kahama', 'Kahama Township Authority'],
    Simiyu: ['Bariadi District', 'Bariadi Town', 'Busega', 'Itilima', 'Maswa', 'Meatu'],
    Singida: ['Ikungi', 'Iramba', 'Itigi District', 'Manyoni', 'Mkalama', 'Singida District', 'Singida Municipal'],
    Songwe: ['Ileje', 'Mbozi', 'Momba', 'Songwe District', 'Tunduma Town'],
    Tabora: ['Igunga', 'Kaliua', 'Nzega District', 'Nzega Town', 'Sikonge', 'Tabora Municipal', 'Urambo'],
    Tanga: ['Handeni District', 'Handeni Town', 'Kilindi', 'Korogwe District', 'Korogwe Town', 'Lushoto', 'Mkinga', 'Muheza', 'Pangani', 'Tanga City'],
    'Dar es Salaam': ['Kinondoni', 'Ilala', 'Temeke'],
    'Kaskazini Pemba': ['Micheweni', 'Wete'],
    'Kaskazini Unguja': ['Kaskazini A', 'Kaskazini B'],
    'Kusini Pemba': ['Chake Chake', 'Mkoani'],
    'Kusini Unguja': ['Kati', 'Kusini'],
    'Mjini Magharibi': ['Mjini', 'Magharibi']
  };

  const regions = Object.keys(districtsByRegion);
  const addOptions = (select, labels, placeholder) => {
    select.replaceChildren(new Option(placeholder, ''));
    labels.forEach(label => select.add(new Option(label, label)));
  };

  document.querySelectorAll('[data-tz-region]').forEach(regionSelect => {
    const container = regionSelect.closest('[data-tz-location]') || regionSelect.closest('form') || document;
    const districtSelect = container.querySelector('[data-tz-district]') || document.querySelector('[data-tz-district]');
    if (!districtSelect) return;
    if (!regionSelect.options || regionSelect.options.length <= 1) addOptions(regionSelect, regions, 'Choose a region');

    const syncDistricts = () => {
      const selectedRegion = regionSelect.value;
      const choices = districtsByRegion[selectedRegion] || [];
      addOptions(districtSelect, choices, selectedRegion ? 'Choose a district / city' : 'Choose a region first');
      districtSelect.disabled = choices.length === 0;
      districtSelect.value = '';
    };
    regionSelect.addEventListener('change', syncDistricts);
    syncDistricts();

    const form = regionSelect.closest('form');
    const locationInput = container.querySelector('[data-tz-location-value]');
    if (form && locationInput) {
      const optionalOnlineLocation = regionSelect.closest('[data-tz-optional-online]');
      const serviceMode = optionalOnlineLocation ? form.querySelector('[name="serviceMode"]') : null;
      const addressInput = optionalOnlineLocation?.querySelector('[data-tz-address]');
      const savedLocationParts = locationInput.value.split(',').map(part => part.trim());
      if (optionalOnlineLocation && savedLocationParts.length >= 4
          && savedLocationParts[2] === 'Tanzania') {
        regionSelect.value = savedLocationParts[1];
        syncDistricts();
        districtSelect.value = savedLocationParts[0];
        if (addressInput) addressInput.value = savedLocationParts.slice(3).join(', ');
      }
      const syncLocationRequirement = () => {
        if (!optionalOnlineLocation) return;
        const needsLocation = serviceMode?.value !== 'REMOTE';
        regionSelect.required = needsLocation;
        districtSelect.required = needsLocation;
        if (addressInput) addressInput.required = needsLocation;
        if (!needsLocation) locationInput.value = '';
      };
      serviceMode?.addEventListener('change', syncLocationRequirement);
      syncLocationRequirement();
      form.addEventListener('submit', () => {
        if (optionalOnlineLocation && serviceMode?.value === 'REMOTE') {
          locationInput.value = '';
          return;
        }
        const address = addressInput?.value?.trim();
        locationInput.value = [districtSelect.value, regionSelect.value, 'Tanzania', address].filter(Boolean).join(', ');
      }, { capture: true });
    }
  });
})();
