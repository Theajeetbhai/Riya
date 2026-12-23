const WEATHER_CODES = {
  0: "Clear sky",
  1: "Mainly clear",
  2: "Partly cloudy",
  3: "Overcast",
  45: "Foggy",
  48: "Rime fog",
  51: "Light drizzle",
  53: "Moderate drizzle",
  55: "Dense drizzle",
  61: "Light rain",
  63: "Moderate rain",
  65: "Heavy rain",
  71: "Light snow",
  80: "Rain showers",
  95: "Thunderstorm",
};

/**
 * Fetches live weather using Open-Meteo (free, no API key required).
 */
export async function fetchWeather(city, fetchImpl = fetch) {
  if (!city || !city.trim()) {
    throw new Error("City name is required.");
  }

  const geoUrl = `https://geocoding-api.open-meteo.com/v1/search?name=${encodeURIComponent(
    city.trim()
  )}&count=1&language=en&format=json`;
  const geoRes = await fetchImpl(geoUrl);
  if (!geoRes.ok) {
    throw new Error(`Geocoding failed with status ${geoRes.status}`);
  }
  const geoData = await geoRes.json();
  const location = geoData?.results?.[0];
  if (!location) {
    return { found: false, city, message: `Could not find location "${city}".` };
  }

  const weatherUrl = `https://api.open-meteo.com/v1/forecast?latitude=${location.latitude}&longitude=${location.longitude}&current=temperature_2m,relative_humidity_2m,apparent_temperature,weather_code,wind_speed_10m&timezone=auto`;
  const weatherRes = await fetchImpl(weatherUrl);
  if (!weatherRes.ok) {
    throw new Error(`Weather API failed with status ${weatherRes.status}`);
  }
  const weatherData = await weatherRes.json();
  const current = weatherData.current || {};

  return {
    found: true,
    location: `${location.name}${location.admin1 ? `, ${location.admin1}` : ""}${
      location.country ? `, ${location.country}` : ""
    }`,
    temperatureC: current.temperature_2m,
    feelsLikeC: current.apparent_temperature,
    humidityPercent: current.relative_humidity_2m,
    windSpeedKmh: current.wind_speed_10m,
    condition: WEATHER_CODES[current.weather_code] || `Code ${current.weather_code}`,
    timezone: weatherData.timezone,
  };
}
