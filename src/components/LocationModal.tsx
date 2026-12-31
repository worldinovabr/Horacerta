import React, { useState } from 'react';
import { Loader2, LocateFixed, MapPin, Search, X } from 'lucide-react';
import { reverseLookupCity, searchCities } from '../hooks/useWeather';
import { SavedCity } from '../types/widget';

interface LocationModalProps {
  currentCity: SavedCity;
  onSelectCity: (city: SavedCity) => void;
  onClose: () => void;
}

export const LocationModal: React.FC<LocationModalProps> = ({
  currentCity,
  onSelectCity,
  onClose,
}) => {
  const [query, setQuery] = useState('');
  const [results, setResults] = useState<SavedCity[]>([]);
  const [searching, setSearching] = useState(false);
  const [locating, setLocating] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const handleSearch = async (e: React.FormEvent) => {
    e.preventDefault();
    if (query.trim().length < 2) return;
    setSearching(true);
    setError(null);
    try {
      const found = await searchCities(query);
      setResults(found);
      if (found.length === 0) {
        setError('Nenhuma cidade encontrada com esse nome.');
      }
    } catch {
      setError('Erro ao buscar cidade. Verifique sua conexão.');
    } finally {
      setSearching(false);
    }
  };

  const handleUseGps = () => {
    if (!navigator.geolocation) {
      setError('Geolocalização não disponível neste navegador.');
      return;
    }
    setLocating(true);
    setError(null);
    navigator.geolocation.getCurrentPosition(
      async (pos) => {
        const name = await reverseLookupCity(
          pos.coords.latitude,
          pos.coords.longitude
        );
        onSelectCity({
          name,
          latitude: pos.coords.latitude,
          longitude: pos.coords.longitude,
        });
        setLocating(false);
        onClose();
      },
      () => {
        setError('Permissão de localização negada. Busque a cidade pelo nome.');
        setLocating(false);
      },
      { timeout: 10000 }
    );
  };

  return (
    <div
      className="fixed inset-0 z-50 flex items-end sm:items-center justify-center bg-black/70 p-4 backdrop-blur-sm"
      role="dialog"
      aria-modal="true"
      aria-labelledby="location-modal-title"
      onClick={onClose}
    >
      <div
        className="w-full max-w-md rounded-2xl border border-[#262E3D] bg-[#141922] p-5 text-slate-100 shadow-2xl"
        onClick={(e) => e.stopPropagation()}
      >
        <div className="flex items-center justify-between gap-3">
          <h3 id="location-modal-title" className="font-display text-lg font-semibold">
            Cidade do clima
          </h3>
          <button
            type="button"
            aria-label="Fechar"
            onClick={onClose}
            className="flex h-9 w-9 items-center justify-center rounded-lg text-slate-400 hover:bg-[#1E2532] hover:text-white"
          >
            <X className="h-4 w-4" />
          </button>
        </div>

        <p className="mt-1 text-xs text-slate-400">
          Atual: <span className="text-slate-200">{currentCity.name}</span>
        </p>

        <form onSubmit={handleSearch} className="mt-4 flex gap-2">
          <div className="relative flex-1">
            <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-500" />
            <input
              type="text"
              value={query}
              onChange={(e) => setQuery(e.target.value)}
              placeholder="Buscar cidade (ex: Rio de Janeiro)"
              className="min-h-[42px] w-full rounded-lg border border-[#2A3342] bg-[#0D1015] pl-9 pr-3 text-sm text-slate-100 placeholder:text-slate-500 focus:border-sky-400 focus:outline-none"
            />
          </div>
          <button
            type="submit"
            disabled={searching}
            className="min-h-[42px] rounded-lg bg-sky-400 px-4 text-xs font-semibold text-[#0D1015] hover:bg-sky-400 disabled:opacity-60 whitespace-nowrap shrink-0"
          >
            {searching ? <Loader2 className="h-4 w-4 animate-spin" /> : 'Buscar'}
          </button>
        </form>

        <button
          type="button"
          disabled={locating}
          onClick={handleUseGps}
          className="mt-3 flex min-h-[42px] w-full items-center justify-center gap-2 rounded-lg border border-[#2A3342] bg-[#1A202B] text-xs font-medium text-slate-200 hover:border-slate-500 disabled:opacity-60"
        >
          {locating ? (
            <Loader2 className="h-4 w-4 animate-spin text-sky-400" />
          ) : (
            <LocateFixed className="h-4 w-4 text-sky-400" />
          )}
          Usar minha localização atual
        </button>

        {error && <p className="mt-3 text-xs text-rose-400">{error}</p>}

        {results.length > 0 && (
          <div className="mt-4 max-h-56 overflow-y-auto divide-y divide-[#1F2633] rounded-lg border border-[#232A38] bg-[#0D1015]">
            {results.map((city, idx) => (
              <button
                key={`${city.name}-${city.latitude}-${idx}`}
                type="button"
                onClick={() => {
                  onSelectCity(city);
                  onClose();
                }}
                className="flex min-h-[48px] w-full items-center gap-3 px-3.5 py-2 text-left text-sm hover:bg-[#161C26]"
              >
                <MapPin className="h-4 w-4 shrink-0 text-sky-400" />
                <div className="min-w-0">
                  <p className="truncate font-medium text-slate-100">{city.name}</p>
                  {city.country && (
                    <p className="truncate text-xs text-slate-400">{city.country}</p>
                  )}
                </div>
              </button>
            ))}
          </div>
        )}
      </div>
    </div>
  );
};
