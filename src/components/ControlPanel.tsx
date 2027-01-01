import React from 'react';
import { MapPin, RefreshCw, RotateCcw } from 'lucide-react';
import { ACCENT_SWATCHES, DIAL_SWATCHES, FONT_OPTIONS } from '../data/presets';
import { RingMetric, WeatherEffectMode, WidgetConfig, WidgetSize } from '../types/widget';
import { Icon3D } from './Icon3D';

interface ControlPanelProps {
  config: WidgetConfig;
  batterySupported: boolean;
  weatherLoading: boolean;
  onChange: (patch: Partial<WidgetConfig>) => void;
  onOpenLocation: () => void;
  onRefreshWeather: () => void;
  onReset: () => void;
}

interface ToggleRowProps {
  label: string;
  description?: string;
  checked: boolean;
  onToggle: () => void;
}

const ToggleRow: React.FC<ToggleRowProps> = ({
  label,
  description,
  checked,
  onToggle,
}) => (
  <button
    type="button"
    role="switch"
    aria-checked={checked}
    onClick={onToggle}
    className="flex min-h-[48px] w-full items-center justify-between gap-4 py-2 text-left transition-colors hover:text-white focus-visible:outline-2 focus-visible:outline-sky-400 rounded-lg"
  >
    <div>
      <p className="text-sm font-medium text-slate-100">{label}</p>
      {description && <p className="text-xs text-slate-400">{description}</p>}
    </div>
    <span
      className={`relative inline-flex h-6 w-11 shrink-0 items-center rounded-full transition-colors ${
        checked ? 'bg-sky-400' : 'bg-[#262E3D]'
      }`}
    >
      <span
        className={`inline-block h-4 w-4 rounded-full bg-[#0D1015] shadow transition-transform ${
          checked ? 'translate-x-6' : 'translate-x-1'
        }`}
      />
    </span>
  </button>
);

export const ControlPanel: React.FC<ControlPanelProps> = React.memo(({
  config,
  batterySupported,
  weatherLoading,
  onChange,
  onOpenLocation,
  onRefreshWeather,
  onReset,
}) => {
  const ringOptions: { id: RingMetric; label: string }[] = [
    { id: 'battery', label: 'Bateria' },
    { id: 'seconds', label: 'Segundos' },
    { id: 'day', label: 'Dia' },
  ];

  const sizeOptions: { id: WidgetSize; label: string }[] = [
    { id: 'auto', label: 'Auto' },
    { id: 'small', label: 'Pequeno' },
    { id: 'medium', label: 'Médio' },
    { id: 'large', label: 'Grande' },
    { id: 'xlarge', label: 'Extra G.' },
  ];

  const fxOptions: { id: WeatherEffectMode; label: string }[] = [
    { id: 'auto', label: 'Auto (Real)' },
    { id: 'sun', label: 'Sol' },
    { id: 'rain', label: 'Chuva' },
    { id: 'storm', label: 'Trovoada' },
  ];

  return (
    <div className="space-y-8">
      {/* Header row */}
      <div className="flex items-end justify-between gap-4 border-b border-[#1F2633] pb-4">
        <div>
          <h2 className="font-display text-xl font-semibold tracking-tight text-slate-100">
            Ajustes do widget
          </h2>
          <p className="mt-1 text-sm text-slate-400">
            Personalize fundo, cores, bordas, tamanhos, clima e bateria em todos os modelos.
          </p>
        </div>
        <button
          type="button"
          onClick={onReset}
          className="inline-flex min-h-[40px] items-center gap-1.5 text-xs font-medium text-slate-400 hover:text-slate-100 transition-colors whitespace-nowrap shrink-0 rounded-md px-2"
        >
          <RotateCcw className="h-3.5 w-3.5" />
          Restaurar
        </button>
      </div>

      {/* Section: Clima e Localização */}
      <section className="space-y-3">
        <div className="flex items-center justify-between gap-2">
          <div className="flex items-center gap-2.5">
            <Icon3D name="temperature" size={28} animate />
            <h3 className="text-sm font-semibold text-slate-200">Temperatura e clima</h3>
          </div>
          <div className="flex items-center gap-1 rounded-lg bg-[#161B24] p-1">
            {(['C', 'F'] as const).map((unit) => (
              <button
                key={unit}
                type="button"
                onClick={() => onChange({ tempUnit: unit })}
                className={`min-h-[30px] rounded-md px-2.5 text-xs font-medium transition-colors ${
                  config.tempUnit === unit
                    ? 'bg-sky-400 text-[#0D1015]'
                    : 'text-slate-300 hover:text-white'
                }`}
              >
                °{unit}
              </button>
            ))}
          </div>
        </div>

        <div className="flex flex-wrap items-center gap-2.5">
          <button
            type="button"
            onClick={onOpenLocation}
            className="inline-flex min-h-[44px] flex-1 items-center gap-2.5 rounded-xl border border-[#232A38] bg-[#141922] px-4 text-left text-sm text-slate-100 hover:border-sky-400/70 transition-colors"
          >
            <MapPin className="h-4 w-4 shrink-0 text-sky-400" />
            <span className="truncate">{config.city.name}</span>
          </button>
          <button
            type="button"
            onClick={onRefreshWeather}
            disabled={weatherLoading}
            className="inline-flex min-h-[44px] items-center gap-2 rounded-xl border border-[#232A38] bg-[#141922] px-4 text-xs font-medium text-slate-200 hover:border-slate-500 disabled:opacity-60 whitespace-nowrap shrink-0"
          >
            <RefreshCw className={`h-3.5 w-3.5 ${weatherLoading ? 'animate-spin' : ''}`} />
            Atualizar clima
          </button>
        </div>

        <div className="flex flex-wrap items-center justify-between gap-2 pt-1">
          <span className="text-xs font-medium text-slate-300">Efeito visual do clima</span>
          <div className="flex flex-wrap items-center gap-1 rounded-lg bg-[#161B24] p-1">
            {fxOptions.map((opt) => (
              <button
                key={opt.id}
                type="button"
                onClick={() => onChange({ weatherEffectMode: opt.id })}
                className={`min-h-[32px] rounded-md px-2.5 text-xs font-medium transition-colors whitespace-nowrap shrink-0 ${
                  config.weatherEffectMode === opt.id
                    ? opt.id === 'sun'
                      ? 'bg-amber-400 text-[#0D1015]'
                      : opt.id === 'storm'
                        ? 'bg-indigo-300 text-[#0D1015]'
                        : 'bg-sky-400 text-[#0D1015]'
                    : 'text-slate-300 hover:text-white'
                }`}
              >
                {opt.label}
              </button>
            ))}
          </div>
        </div>

        <div className="space-y-1">
          <ToggleRow
            label="Mostrar laterais (clima e bateria)"
            description="Mostra ou oculta os painéis de temperatura e bateria em todos os modelos."
            checked={config.showSideCircles}
            onToggle={() => onChange({ showSideCircles: !config.showSideCircles })}
          />
          <ToggleRow
            label="Mostrar clima no círculo central"
            checked={config.showWeather}
            onToggle={() => onChange({ showWeather: !config.showWeather })}
          />
          <ToggleRow
            label="Mostrar ícones 3D animados"
            checked={config.showIcons3d}
            onToggle={() => onChange({ showIcons3d: !config.showIcons3d })}
          />
        </div>

        <div className="flex items-center justify-between gap-2 pt-1">
          <span className="text-xs font-medium text-slate-300">Posição da cidade e grau</span>
          <div className="flex items-center gap-1 rounded-lg bg-[#161B24] p-1">
            {[
              { id: 'inside' as const, label: 'Dentro' },
              { id: 'below' as const, label: 'Abaixo' },
            ].map((opt) => (
              <button
                key={opt.id}
                type="button"
                onClick={() => onChange({ cityPosition: opt.id })}
                className={`min-h-[32px] rounded-md px-3 text-xs font-medium transition-colors whitespace-nowrap shrink-0 ${
                  config.cityPosition === opt.id
                    ? 'bg-sky-400 text-[#0D1015]'
                    : 'text-slate-300 hover:text-white'
                }`}
              >
                {opt.label}
              </button>
            ))}
          </div>
        </div>

        <div className="space-y-2 pt-1">
          <div className="flex items-center justify-between text-xs">
            <span className="text-slate-300">Tamanho da cidade, data e graus</span>
            <span className="font-mono tabular-nums text-slate-200">
              {config.cityFontScale}%
            </span>
          </div>
          <input
            type="range"
            min={80}
            max={260}
            value={config.cityFontScale}
            onChange={(e) => onChange({ cityFontScale: Number(e.target.value) })}
            className="studio-range"
          />
        </div>
      </section>

      {/* Section: Arco luminoso e Bateria */}
      <section className="space-y-4 border-t border-[#1F2633] pt-6">
        <div className="flex items-center justify-between gap-2">
          <div className="flex items-center gap-2.5">
            <Icon3D name="battery" size={28} animate />
            <h3 className="text-sm font-semibold text-slate-200">Bateria e anel</h3>
          </div>
          <div className="flex items-center gap-1 rounded-lg bg-[#161B24] p-1">
            {ringOptions.map((opt) => (
              <button
                key={opt.id}
                type="button"
                onClick={() => onChange({ ringMetric: opt.id })}
                className={`min-h-[34px] rounded-md px-3 text-xs font-medium transition-colors whitespace-nowrap shrink-0 ${
                  config.ringMetric === opt.id
                    ? 'bg-sky-400 text-[#0D1015]'
                    : 'text-slate-300 hover:text-white'
                }`}
              >
                {opt.label}
              </button>
            ))}
          </div>
        </div>

        <div className="space-y-2.5">
          <div className="flex items-center justify-between text-xs text-slate-400">
            <span>Cor do anel</span>
            <span className="font-mono tabular-nums uppercase text-slate-300">
              {config.accentColor}
            </span>
          </div>
          <div className="flex flex-wrap items-center gap-2.5">
            {ACCENT_SWATCHES.map((swatch) => {
              const active =
                config.accentColor.toLowerCase() === swatch.hex.toLowerCase();
              return (
                <button
                  key={swatch.hex}
                  type="button"
                  title={swatch.name}
                  aria-label={`Cor do anel: ${swatch.name}`}
                  onClick={() => onChange({ accentColor: swatch.hex })}
                  className={`h-9 w-9 rounded-full border border-white/15 transition-transform ${
                    active
                      ? 'ring-2 ring-white ring-offset-2 ring-offset-[#0D1015] scale-105'
                      : 'hover:scale-105'
                  }`}
                  style={{ backgroundColor: swatch.hex }}
                />
              );
            })}
            <label
              className="flex h-9 w-9 cursor-pointer items-center justify-center rounded-full border border-dashed border-slate-500 text-xs text-slate-300 hover:border-sky-400"
              title="Escolher outra cor"
            >
              +
              <input
                type="color"
                aria-label="Cor personalizada do anel"
                value={config.accentColor}
                onChange={(e) => onChange({ accentColor: e.target.value })}
                className="sr-only"
              />
            </label>
          </div>
        </div>

        <ToggleRow
          label="Barra do dia junto com segundos"
          description="Adiciona um anel interno dourado mostrando o progresso das 24h do dia."
          checked={config.showDayWithSeconds}
          onToggle={() =>
            onChange({
              showDayWithSeconds: !config.showDayWithSeconds,
              ringMetric: !config.showDayWithSeconds ? 'seconds' : config.ringMetric,
            })
          }
        />

        <ToggleRow
          label="Testar animação 3D da bateria"
          description="Ativa automaticamente ao carregar ou com bateria baixa (≤20%)."
          checked={config.previewChargingAnim}
          onToggle={() => onChange({ previewChargingAnim: !config.previewChargingAnim })}
        />

        {!batterySupported && (
          <div className="space-y-2 pt-1">
            <div className="flex items-center justify-between text-xs">
              <span className="text-slate-300">Simular nível da bateria (prévia)</span>
              <span className="font-mono tabular-nums text-slate-200">
                {config.previewBattery}%
              </span>
            </div>
            <input
              type="range"
              min={5}
              max={100}
              value={config.previewBattery}
              onChange={(e) => onChange({ previewBattery: Number(e.target.value) })}
              className="studio-range"
            />
            <p className="text-xs text-slate-500">
              No Android Chrome e no APK nativo a bateria é lida automaticamente do celular.
            </p>
          </div>
        )}
      </section>

      {/* Section: Animações */}
      <section className="space-y-3 border-t border-[#1F2633] pt-6">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <div>
            <h3 className="text-sm font-semibold text-slate-200">Animações</h3>
            <p className="text-xs text-slate-400">
              Escolha quais efeitos ficam ativos no relógio. No widget da tela inicial o Android limita movimentos contínuos para economizar bateria.
            </p>
          </div>
          <div className="flex items-center gap-1 rounded-lg bg-[#161B24] p-1">
            <button
              type="button"
              onClick={() =>
                onChange({
                  animRing: true,
                  animIcons3d: true,
                  animWeatherFx: true,
                  animCharging3d: true,
                })
              }
              className="min-h-[30px] rounded-md px-2.5 text-xs font-medium text-slate-200 hover:bg-[#232A38] transition-colors whitespace-nowrap"
            >
              Todas
            </button>
            <button
              type="button"
              onClick={() =>
                onChange({
                  animRing: false,
                  animIcons3d: false,
                  animWeatherFx: false,
                  animCharging3d: false,
                })
              }
              className="min-h-[30px] rounded-md px-2.5 text-xs font-medium text-slate-400 hover:bg-[#232A38] hover:text-white transition-colors whitespace-nowrap"
            >
              Modo leve
            </button>
          </div>
        </div>

        <div className="space-y-1">
          <ToggleRow
            label="Anel do minuto suave"
            description="Movimento contínuo do ponto luminoso ao redor do círculo."
            checked={config.animRing}
            onToggle={() => onChange({ animRing: !config.animRing })}
          />
          <div className="space-y-2 rounded-xl border border-[#1F2633] bg-[#12161E]/70 px-3 py-2.5 my-1">
            <div className="flex items-center justify-between gap-2 text-xs">
              <span className="font-medium text-slate-200">Velocidade do ponteiro do radar</span>
              <span className="font-mono tabular-nums text-sky-300">
                {(() => {
                  const sp = Math.max(25, Math.min(1200, config.radarSpeed ?? 100));
                  const mult = sp / 100;
                  const sec = Math.round(60 / mult);
                  return sp === 100 ? '1× (60s · relógio)' : `${mult % 1 === 0 ? mult.toFixed(0) : mult.toFixed(2).replace(/0$/, '')}× (${sec}s)`;
                })()}
              </span>
            </div>
            <input
              type="range"
              min={25}
              max={1200}
              step={25}
              value={Math.max(25, Math.min(1200, config.radarSpeed ?? 100))}
              onChange={(e) => onChange({ radarSpeed: Number(e.target.value) })}
              className="studio-range"
            />
            <div className="flex flex-wrap items-center gap-1.5 pt-0.5">
              {[
                { val: 50, label: '0.5×' },
                { val: 100, label: '1× (60s)' },
                { val: 200, label: '2×' },
                { val: 400, label: '4×' },
                { val: 600, label: '6×' },
                { val: 1000, label: '10×' },
                { val: 1200, label: '12×' },
              ].map((preset) => {
                const active = (config.radarSpeed ?? 100) === preset.val;
                return (
                  <button
                    key={preset.val}
                    type="button"
                    onClick={() => onChange({ radarSpeed: preset.val })}
                    className={`min-h-[28px] rounded-md px-2.5 text-[11px] font-medium transition-colors ${
                      active
                        ? 'bg-sky-400 text-[#0D1015]'
                        : 'bg-[#1A212E] text-slate-300 hover:bg-[#232C3D] hover:text-white'
                    }`}
                  >
                    {preset.label}
                  </button>
                );
              })}
            </div>
          </div>
          <ToggleRow
            label="Ícones 3D animados"
            description="Flutuação leve nos ícones de clima, temperatura, bateria e paleta."
            checked={config.animIcons3d}
            onToggle={() => onChange({ animIcons3d: !config.animIcons3d })}
          />
          <ToggleRow
            label="Efeitos de clima (sol, chuva e trovoada)"
            description="Raios solares, nuvens, chuva caindo ou relâmpagos."
            checked={config.animWeatherFx}
            onToggle={() => onChange({ animWeatherFx: !config.animWeatherFx })}
          />
          <ToggleRow
            label="Energia da bateria"
            description="Animação contínua em vermelho, amarelo e verde conforme o nível da bateria."
            checked={config.animCharging3d}
            onToggle={() => onChange({ animCharging3d: !config.animCharging3d })}
          />
        </div>
      </section>

      {/* Section: Mostrador */}
      <section className="space-y-4 border-t border-[#1F2633] pt-6">
        <div className="flex items-center gap-2.5">
          <Icon3D name="palette" size={28} animate />
          <h3 className="text-sm font-semibold text-slate-200">Acabamento do mostrador</h3>
        </div>
        <div className="grid grid-cols-2 gap-2.5 sm:grid-cols-3">
          {DIAL_SWATCHES.map((theme) => {
            const active =
              config.bgColor.toLowerCase() === theme.bgColor.toLowerCase();
            return (
              <button
                key={theme.name}
                type="button"
                onClick={() =>
                  onChange({
                    bgColor: theme.bgColor,
                    bezelColor: theme.bezelColor,
                    textColor: theme.textColor,
                  })
                }
                className={`flex min-h-[48px] items-center gap-2.5 rounded-xl border px-3 py-2 text-left text-xs font-medium transition-colors ${
                  active
                    ? 'border-sky-400 bg-sky-400/10 text-white'
                    : 'border-[#232A38] bg-[#141922] text-slate-300 hover:border-slate-500'
                }`}
              >
                <span
                  className="h-5 w-5 shrink-0 rounded-full"
                  style={{
                    backgroundColor: theme.bgColor,
                    border: `2.5px solid ${theme.bezelColor}`,
                  }}
                />
                <span className="truncate">{theme.name}</span>
              </button>
            );
          })}
        </div>

        <div className="space-y-2 pt-1">
          <div className="flex items-center justify-between gap-2 text-xs">
            <span className="text-slate-300">Opacidade do fundo</span>
            <div className="flex items-center gap-2">
              <button
                type="button"
                onClick={() => onChange({ bgOpacity: config.bgOpacity <= 4 ? 30 : 0 })}
                className={`rounded-md px-2 py-0.5 text-[11px] font-medium transition-colors ${
                  config.bgOpacity <= 4
                    ? 'bg-sky-400 text-[#0D1015]'
                    : 'border border-[#2A3342] bg-[#161B24] text-slate-300 hover:text-white'
                }`}
              >
                {config.bgOpacity <= 4 ? 'Sem fundo ✓' : 'Remover fundo'}
              </button>
              <span className="font-mono tabular-nums text-slate-200">
                {config.bgOpacity === 0 ? '0%' : `${config.bgOpacity}%`}
              </span>
            </div>
          </div>
          <input
            type="range"
            min={0}
            max={100}
            value={config.bgOpacity}
            onChange={(e) => onChange({ bgOpacity: Number(e.target.value) })}
            className="studio-range"
          />
        </div>

        <div className="flex flex-wrap items-center justify-between gap-2 pt-1">
          <span className="text-xs font-medium text-slate-300">Tamanho do widget</span>
          <div className="flex flex-wrap items-center gap-1 rounded-lg bg-[#161B24] p-1">
            {sizeOptions.map((opt) => (
              <button
                key={opt.id}
                type="button"
                onClick={() => onChange({ widgetSize: opt.id })}
                className={`min-h-[32px] rounded-md px-2.5 text-xs font-medium transition-colors whitespace-nowrap shrink-0 ${
                  config.widgetSize === opt.id
                    ? 'bg-sky-400 text-[#0D1015]'
                    : 'text-slate-300 hover:text-white'
                }`}
              >
                {opt.label}
              </button>
            ))}
          </div>
        </div>

        <div className="space-y-2 pt-1">
          <div className="flex items-center justify-between text-xs">
            <span className="text-slate-300">Separação dos círculos laterais</span>
            <span className="font-mono tabular-nums text-slate-200">
              {config.sideSpread === 0 ? 'Juntos' : `+${config.sideSpread} px`}
            </span>
          </div>
          <input
            type="range"
            min={0}
            max={48}
            step={2}
            value={config.sideSpread}
            onChange={(e) => onChange({ sideSpread: Number(e.target.value) })}
            className="studio-range"
          />
        </div>

        <div className="space-y-2 pt-1">
          <div className="flex items-center justify-between text-xs">
            <span className="text-slate-300">Tamanho dos ícones 3D</span>
            <span className="font-mono tabular-nums text-slate-200">
              {config.iconScale}%
            </span>
          </div>
          <input
            type="range"
            min={60}
            max={220}
            value={config.iconScale}
            onChange={(e) => onChange({ iconScale: Number(e.target.value) })}
            className="studio-range"
          />
        </div>

        <div className="flex items-center justify-between gap-2 pt-1">
          <span className="text-xs font-medium text-slate-300">Posição da hora</span>
          <div className="flex items-center gap-1 rounded-lg bg-[#161B24] p-1">
            {[
              { id: 'inside' as const, label: 'Dentro' },
              { id: 'above' as const, label: 'Acima' },
            ].map((opt) => (
              <button
                key={opt.id}
                type="button"
                onClick={() => {
                  if (opt.id === 'above') {
                    onChange({
                      clockPosition: 'above',
                      clockScale: config.clockScale < 130 ? 160 : config.clockScale,
                    });
                  } else {
                    onChange({
                      clockPosition: 'inside',
                      clockScale: Math.min(config.clockScale, 260),
                    });
                  }
                }}
                className={`min-h-[32px] rounded-md px-3 text-xs font-medium transition-colors whitespace-nowrap shrink-0 ${
                  config.clockPosition === opt.id
                    ? 'bg-sky-400 text-[#0D1015]'
                    : 'text-slate-300 hover:text-white'
                }`}
              >
                {opt.label}
              </button>
            ))}
          </div>
        </div>

        <div className="space-y-2 pt-1">
          <div className="flex items-center justify-between text-xs">
            <span className="text-slate-300">
              Tamanho da hora{config.clockPosition === 'above' ? ' (externa)' : ''}
            </span>
            <span className="font-mono tabular-nums text-slate-200">
              {config.clockScale}%
            </span>
          </div>
          <input
            type="range"
            min={75}
            max={config.clockPosition === 'above' ? 300 : 260}
            value={Math.min(config.clockScale, config.clockPosition === 'above' ? 300 : 260)}
            onChange={(e) => onChange({ clockScale: Number(e.target.value) })}
            className="studio-range"
          />
        </div>

        <div className="space-y-2 pt-1">
          <div className="flex items-center justify-between text-xs">
            <span className="text-slate-300">Espessura da borda</span>
            <span className="font-mono tabular-nums text-slate-200">
              {config.bezelWidth.toFixed(1)} dp
            </span>
          </div>
          <input
            type="range"
            min={0}
            max={7}
            step={0.5}
            value={config.bezelWidth}
            onChange={(e) => onChange({ bezelWidth: Number(e.target.value) })}
            className="studio-range"
          />
        </div>
      </section>

      {/* Section: Tipografia & Hora */}
      <section className="space-y-4 border-t border-[#1F2633] pt-6">
        <div className="flex items-center gap-2.5">
          <Icon3D name="clock" size={28} animate />
          <h3 className="text-sm font-semibold text-slate-200">Relógio e tipografia</h3>
        </div>
        <div className="grid grid-cols-2 gap-2.5">
          {FONT_OPTIONS.map((font) => {
            const active = config.fontId === font.id;
            return (
              <button
                key={font.id}
                type="button"
                onClick={() => onChange({ fontId: font.id })}
                className={`flex min-h-[64px] flex-col items-start justify-center rounded-xl border px-3.5 py-2 text-left transition-colors ${
                  active
                    ? 'border-sky-400 bg-sky-400/10 text-white'
                    : 'border-[#232A38] bg-[#141922] text-slate-300 hover:border-slate-500'
                }`}
              >
                <span
                  className={`${font.sampleClass} ${
                    config.thinDigits ? 'font-extralight' : 'font-normal'
                  } text-xl leading-none tabular-nums`}
                >
                  4:43
                </span>
                <span className="mt-1.5 text-xs text-slate-400">
                  {font.label} · {font.note}
                </span>
              </button>
            );
          })}
        </div>

        <div className="flex items-center justify-between py-1">
          <span className="text-sm text-slate-300">Formato da hora</span>
          <div className="flex items-center gap-1 rounded-lg bg-[#161B24] p-1">
            <button
              type="button"
              onClick={() => onChange({ use24Hour: true })}
              className={`min-h-[34px] rounded-md px-3 text-xs font-medium transition-colors ${
                config.use24Hour
                  ? 'bg-sky-400 text-[#0D1015]'
                  : 'text-slate-300 hover:text-white'
              }`}
            >
              24 horas
            </button>
            <button
              type="button"
              onClick={() => onChange({ use24Hour: false })}
              className={`min-h-[34px] rounded-md px-3 text-xs font-medium transition-colors ${
                !config.use24Hour
                  ? 'bg-sky-400 text-[#0D1015]'
                  : 'text-slate-300 hover:text-white'
              }`}
            >
              12 horas
            </button>
          </div>
        </div>

        <div className="space-y-1">
          <ToggleRow
            label="Números finos (estilo original)"
            checked={config.thinDigits}
            onToggle={() => onChange({ thinDigits: !config.thinDigits })}
          />
          <ToggleRow
            label="Mostrar segundos"
            checked={config.showSeconds}
            onToggle={() => onChange({ showSeconds: !config.showSeconds })}
          />
          <ToggleRow
            label="Mostrar data abaixo da hora"
            checked={config.showDate}
            onToggle={() => onChange({ showDate: !config.showDate })}
          />
          <ToggleRow
            label="Separador piscante"
            checked={config.blinkColon}
            onToggle={() => onChange({ blinkColon: !config.blinkColon })}
          />
        </div>
      </section>
    </div>
  );
});
