import { useCallback, useEffect, useState } from 'react';
import { SavedCity, TempUnit, WeatherData } from '../types/widget';

const WEATHER_CACHE_KEY = 'horawidget_weather_cache_v1';

function readCache(cityName: string): WeatherData | null {
  try {
    const raw = localStorage.getItem(WEATHER_CACHE_KEY);
    if (!raw) return null;
    const parsed = JSON.parse(raw) as WeatherData;
    if (parsed.cityName.toLowerCase() === cityName.toLowerCase()) {
      return parsed;
    }
    return null;
  } catch {
    return null;
  }
}

export async function searchCities(query: string): Promise<SavedCity[]> {
  const trimmed = query.trim();
  if (trimmed.length < 2) return [];
  const url = `https://geocoding-api.open-meteo.com/v1/search?name=${encodeURIComponent(
    trimmed
  )}&count=6&language=pt&format=json`;
  const res = await fetch(url);
  if (!res.ok) throw new Error('Falha ao buscar cidades');
  const data = (await res.json()) as {
    results?: {
      name: string;
      country?: string;
      admin1?: string;
      latitude: number;
      longitude: number;
    }[];
  };
  return (data.results ?? []).map((item) => ({
    name: item.name,
    country: [item.admin1, item.country].filter(Boolean).join(', '),
    latitude: item.latitude,
    longitude: item.longitude,
  }));
}

export async function reverseLookupCity(lat: number, lon: number): Promise<string> {
  try {
    const res = await fetch(
      `https://api.bigdatacloud.net/data/reverse-geocode-client?latitude=${lat}&longitude=${lon}&localityLanguage=pt`
    );
    if (!res.ok) return 'Minha localização';
    const data = (await res.json()) as { city?: string; locality?: string };
    return data.city || data.locality || 'Minha localização';
  } catch {
    return 'Minha localização';
  }
}

export function formatTemp(celsius: number, unit: TempUnit): string {
  const value = unit === 'F' ? (celsius * 9) / 5 + 32 : celsius;
  return `${Math.round(value)}°`;
}

export function getWeatherLabelPt(code: number): string {
  if (code === 0) return 'Céu limpo';
  if (code <= 2) return 'Parcialmente nublado';
  if (code === 3) return 'Nublado';
  if (code === 45 || code === 48) return 'Neblina';
  if (code >= 51 && code <= 67) return 'Chuva leve';
  if (code >= 71 && code <= 77) return 'Neve';
  if (code >= 80 && code <= 82) return 'Pancadas de chuva';
  if (code >= 95) return 'Tempestade';
  return 'Tempo variável';
}

export function useWeather(city: SavedCity) {
  const [weather, setWeather] = useState<WeatherData | null>(() => readCache(city.name));
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const fetchWeather = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const url = `https://api.open-meteo.com/v1/forecast?latitude=${city.latitude}&longitude=${city.longitude}&current=temperature_2m,weather_code,is_day,wind_speed_10m&daily=temperature_2m_max,temperature_2m_min,precipitation_probability_max&timezone=auto&forecast_days=1`;
      const res = await fetch(url);
      if (!res.ok) throw new Error('Clima indisponível');
      const data = (await res.json()) as {
        current: {
          temperature_2m: number;
          weather_code: number;
          is_day: number;
          wind_speed_10m?: number;
        };
        daily: {
          temperature_2m_max: number[];
          temperature_2m_min: number[];
          precipitation_probability_max?: number[];
        };
      };
      const next: WeatherData = {
        cityName: city.name,
        temp: data.current.temperature_2m,
        maxTemp: data.daily.temperature_2m_max[0] ?? data.current.temperature_2m,
        minTemp: data.daily.temperature_2m_min[0] ?? data.current.temperature_2m,
        weatherCode: data.current.weather_code,
        isDay: data.current.is_day === 1,
        windSpeedKmh:
          typeof data.current.wind_speed_10m === 'number' &&
          Number.isFinite(data.current.wind_speed_10m)
            ? data.current.wind_speed_10m
            : undefined,
        rainProbability:
          typeof data.daily.precipitation_probability_max?.[0] === 'number' &&
          Number.isFinite(data.daily.precipitation_probability_max[0])
            ? data.daily.precipitation_probability_max[0]
            : undefined,
        updatedAt: Date.now(),
      };
      setWeather(next);
      try {
        localStorage.setItem(WEATHER_CACHE_KEY, JSON.stringify(next));
      } catch {
        // ignore quota errors
      }
    } catch {
      setError('Não foi possível atualizar o clima agora.');
    } finally {
      setLoading(false);
    }
  }, [city.latitude, city.longitude, city.name]);

  useEffect(() => {
    const cached = readCache(city.name);
    if (cached) {
      setWeather(cached);
    }
    fetchWeather();
    const interval = window.setInterval(fetchWeather, 15 * 60 * 1000);
    return () => window.clearInterval(interval);
  }, [city.name, fetchWeather]);

  return { weather, loading, error, refresh: fetchWeather };
}
