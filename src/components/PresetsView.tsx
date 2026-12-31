import React from 'react';
import { Check } from 'lucide-react';
import { WALLPAPERS, WIDGET_PRESETS } from '../data/presets';
import { WeatherData, WidgetConfig, WidgetPreset } from '../types/widget';
import { TripleCircleWidget } from './TripleCircleWidget';

interface PresetsViewProps {
  currentConfig: WidgetConfig;
  now: Date;
  weather: WeatherData | null;
  batteryLevel: number;
  batteryCharging: boolean;
  onApplyPreset: (preset: WidgetPreset) => void;
}

export const PresetsView: React.FC<PresetsViewProps> = ({
  currentConfig,
  now,
  weather,
  batteryLevel,
  batteryCharging,
  onApplyPreset,
}) => {
  return (
    <section className="space-y-6">
      <div className="border-b border-[#1F2633] pb-4">
        <h2 className="font-display text-2xl font-semibold tracking-tight text-slate-100">
          Estilos circulares
        </h2>
        <p className="mt-1 text-sm text-slate-400">
          Toque em um tema para aplicar na hora mantendo sua cidade, clima e bateria atuais.
        </p>
      </div>

      <div className="grid grid-cols-1 gap-5 sm:grid-cols-2 lg:grid-cols-3">
        {WIDGET_PRESETS.map((preset) => {
          const mergedConfig: WidgetConfig = {
            ...currentConfig,
            ...preset.config,
            animRing: false,
            animIcons3d: false,
            animWeatherFx: false,
            animCharging3d: false,
          };
          const wp = WALLPAPERS.find((w) => w.id === preset.wallpaperId) ?? WALLPAPERS[0];
          const isShowcase = mergedConfig.styleMode !== 'triple' && mergedConfig.styleMode !== 'compact';
          const isClockAbove = !isShowcase && (mergedConfig.clockPosition ?? 'inside') === 'above';
          const isMatch =
            currentConfig.styleMode === mergedConfig.styleMode &&
            (currentConfig.clockPosition ?? 'inside') === (mergedConfig.clockPosition ?? 'inside') &&
            currentConfig.fontId === mergedConfig.fontId &&
            currentConfig.bgColor.toLowerCase() === mergedConfig.bgColor.toLowerCase() &&
            currentConfig.accentColor.toLowerCase() ===
              mergedConfig.accentColor.toLowerCase() &&
            currentConfig.showSideCircles === mergedConfig.showSideCircles &&
            currentConfig.ringMetric === mergedConfig.ringMetric;

          return (
            <button
              key={preset.id}
              type="button"
              onClick={() => onApplyPreset(preset)}
              className={`group flex flex-col overflow-hidden rounded-2xl border text-left transition-all focus-visible:outline-2 focus-visible:outline-sky-400 ${
                isMatch
                  ? 'border-sky-400 bg-[#161B24]'
                  : 'border-[#232A38] bg-[#141922] hover:border-slate-500'
              }`}
            >
              <div
                className="relative flex min-h-[214px] items-center justify-center overflow-hidden p-3"
                style={{ background: wp.cssBg }}
              >
                {wp.src && (
                  <img
                    src={wp.src}
                    alt=""
                    referrerPolicy="no-referrer"
                    className="absolute inset-0 h-full w-full object-cover transition-transform duration-300 group-hover:scale-[1.03]"
                  />
                )}
                <div className="relative z-10">
                  <TripleCircleWidget
                    config={mergedConfig}
                    now={now}
                    weather={weather}
                    batteryLevel={batteryLevel}
                    batteryCharging={batteryCharging}
                    scale={isShowcase ? 0.82 : isClockAbove ? 0.68 : 0.78}
                    interactive={false}
                  />
                </div>
              </div>

              <div className="flex flex-1 flex-col justify-between p-4">
                <div>
                  <div className="flex items-center justify-between gap-2">
                    <h3 className="text-sm font-semibold text-slate-100">
                      {preset.name}
                    </h3>
                    {isMatch && (
                      <span className="inline-flex items-center gap-1 text-xs font-medium text-sky-400">
                        <Check className="h-3.5 w-3.5" />
                        Em uso
                      </span>
                    )}
                  </div>
                  <p className="mt-1 text-xs leading-relaxed text-slate-400">
                    {preset.description}
                  </p>
                </div>

                <p className="mt-3 text-xs text-slate-500">
                  {isShowcase
                    ? 'Modelo realista animado · Hora grande'
                    : (
                      <>
                        {isClockAbove ? 'Hora acima · ' : ''}
                        {mergedConfig.showSideCircles ? '3 círculos' : '1 círculo'} ·{' '}
                        {mergedConfig.bgOpacity <= 4
                          ? 'Totalmente transparente'
                          : mergedConfig.bgOpacity <= 35
                            ? `Transparente ${mergedConfig.bgOpacity}%`
                            : `Opacidade ${mergedConfig.bgOpacity}%`}{' '}
                        · Anel:{' '}
                        {mergedConfig.ringMetric === 'seconds'
                          ? 'minuto'
                          : mergedConfig.ringMetric === 'battery'
                            ? 'bateria'
                            : 'dia'}
                      </>
                    )}
                </p>
              </div>
            </button>
          );
        })}
      </div>
    </section>
  );
};
