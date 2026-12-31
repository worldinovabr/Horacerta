import React, { useMemo, useState } from 'react';
import {
  Check,
  Copy,
  Download,
  FileCode2,
  FolderArchive,
  Maximize2,
  Smartphone,
} from 'lucide-react';
import { WidgetConfig } from '../types/widget';
import {
  downloadAndroidProjectZip,
  generateAndroidFiles,
} from '../utils/androidExport';
import { PWAInstallButton } from './PWAInstallButton';

interface ExportApkViewProps {
  config: WidgetConfig;
  onChange: (patch: Partial<WidgetConfig>) => void;
  onOpenFullscreen: () => void;
}

type CodeTab = 'layout' | 'bg' | 'provider' | 'workflow';

export const ExportApkView: React.FC<ExportApkViewProps> = ({
  config,
  onChange,
  onOpenFullscreen,
}) => {
  const [downloading, setDownloading] = useState(false);
  const [downloadedFile, setDownloadedFile] = useState<string | null>(null);
  const [exportError, setExportError] = useState<string | null>(null);
  const [activeCode, setActiveCode] = useState<CodeTab>('layout');
  const [copied, setCopied] = useState(false);

  const generated = useMemo(() => generateAndroidFiles(config), [config]);

  const codeEntries: Record<CodeTab, { label: string; path: string; content: string }> = {
    layout: {
      label: 'Layout XML',
      path: 'res/layout/widget_digital_clock.xml',
      content: generated.widgetLayoutXml,
    },
    bg: {
      label: 'Círculo XML',
      path: 'res/drawable/circle_bg.xml',
      content: generated.widgetBgXml,
    },
    provider: {
      label: 'Provider Kotlin',
      path: 'ClockWidgetProvider.kt',
      content: generated.providerKt,
    },
    workflow: {
      label: 'Build APK (CI)',
      path: '.github/workflows/build-apk.yml',
      content: generated.githubWorkflowYml,
    },
  };

  const handleDownloadZip = async () => {
    setDownloading(true);
    setExportError(null);
    try {
      const fileName = await downloadAndroidProjectZip(config);
      setDownloadedFile(fileName);
    } catch {
      setExportError('Não foi possível gerar o arquivo ZIP neste navegador. Tente novamente.');
    } finally {
      setDownloading(false);
    }
  };

  const handleCopyCode = async () => {
    try {
      await navigator.clipboard.writeText(codeEntries[activeCode].content);
      setCopied(true);
      window.setTimeout(() => setCopied(false), 1800);
    } catch {
      setCopied(false);
    }
  };

  return (
    <section className="space-y-10">
      {/* Intro */}
      <div className="border-b border-[#1F2633] pb-5">
        <h2 className="font-display text-2xl font-semibold tracking-tight text-slate-100">
          Colocar no seu Android
        </h2>
        <p className="mt-2 max-w-2xl text-sm leading-relaxed text-slate-400">
          O navegador não consegue compilar e assinar um arquivo <span className="text-slate-200 font-medium">.apk</span> diretamente. Por isso você tem duas opções reais: instalar o app agora no celular ou baixar o projeto Android pronto para gerar o APK do widget nativo da tela inicial.
        </p>
      </div>

      {/* Two Clear Options */}
      <div className="grid grid-cols-1 gap-6 lg:grid-cols-2 items-stretch">
        {/* Option 1: Install as PWA right now */}
        <div className="flex flex-col justify-between rounded-2xl border border-[#232A38] bg-[#141922] p-6">
          <div>
            <div className="flex items-center gap-2.5 text-sky-400">
              <Smartphone className="h-5 w-5" />
              <span className="text-xs font-semibold tracking-wide">Opção 1 · Imediata</span>
            </div>
            <h3 className="mt-3 font-display text-xl font-semibold text-slate-100">
              Instalar agora no celular
            </h3>
            <p className="mt-2 text-sm leading-relaxed text-slate-400">
              Instala o HoraWidget direto na tela do seu Android pelo navegador, sem precisar de computador. Funciona offline e mantém a tela acesa no modo relógio de mesa.
            </p>
            <ul className="mt-4 space-y-2 text-sm text-slate-300">
              <li>— Funciona sem internet após instalar</li>
              <li>— Modo tela cheia com controle de brilho</li>
              <li>— Suas cores e fontes ficam salvas no aparelho</li>
            </ul>
          </div>

          <div className="mt-6 flex flex-wrap items-center gap-3 pt-4 border-t border-[#1F2633]">
            <PWAInstallButton />
            <button
              type="button"
              onClick={onOpenFullscreen}
              className="inline-flex min-h-[42px] items-center gap-2 rounded-lg border border-[#2A3342] bg-[#1B212C] px-4 text-sm font-medium text-slate-100 hover:border-slate-500 transition-colors whitespace-nowrap shrink-0"
            >
              <Maximize2 className="h-4 w-4" />
              Abrir relógio
            </button>
          </div>
        </div>

        {/* Option 2: Download real Android Studio Project to build APK */}
        <div className="flex flex-col justify-between rounded-2xl border border-sky-400/35 bg-[#141922] p-6">
          <div>
            <div className="flex items-center gap-2.5 text-sky-400">
              <FolderArchive className="h-5 w-5" />
              <span className="text-xs font-semibold tracking-wide">
                Opção 2 · Widget nativo (.APK)
              </span>
            </div>
            <h3 className="mt-3 font-display text-xl font-semibold text-slate-100">
              Baixar projeto Android para gerar APK
            </h3>
            <p className="mt-2 text-sm leading-relaxed text-slate-400">
              Gera um pacote ZIP completo em Kotlin com <span className="text-slate-200 font-medium">AppWidgetProvider</span> e <span className="text-slate-200 font-medium">TextClock</span> usando suas cores, borda, formato e tamanho atuais — pronto para compilar no Android Studio ou automaticamente via GitHub Actions.
            </p>

            {/* App & Package customization inputs */}
            <div className="mt-5 grid grid-cols-1 gap-3 sm:grid-cols-2">
              <label className="space-y-1.5">
                <span className="block text-xs font-medium text-slate-300">
                  Nome do app
                </span>
                <input
                  type="text"
                  value={config.appName}
                  onChange={(e) => onChange({ appName: e.target.value })}
                  maxLength={28}
                  className="min-h-[42px] w-full rounded-lg border border-[#2A3342] bg-[#0D1015] px-3 text-sm text-slate-100 placeholder:text-slate-500 focus:border-sky-400 focus:outline-none"
                  placeholder="HoraWidget"
                />
              </label>

              <label className="space-y-1.5">
                <span className="block text-xs font-medium text-slate-300">
                  Pacote Android
                </span>
                <input
                  type="text"
                  value={config.packageName}
                  onChange={(e) => onChange({ packageName: e.target.value })}
                  maxLength={48}
                  className="min-h-[42px] w-full rounded-lg border border-[#2A3342] bg-[#0D1015] px-3 font-mono text-xs text-slate-100 placeholder:text-slate-500 focus:border-sky-400 focus:outline-none"
                  placeholder="com.horawidget.clock"
                />
              </label>
            </div>
          </div>

          <div className="mt-6 space-y-2.5 pt-4 border-t border-[#1F2633]">
            <button
              type="button"
              disabled={downloading}
              onClick={handleDownloadZip}
              className="inline-flex min-h-[46px] w-full items-center justify-center gap-2 rounded-lg bg-sky-400 px-5 text-sm font-semibold text-[#0D1015] transition-colors hover:bg-sky-400 disabled:opacity-60 active:scale-[0.99]"
            >
              <Download className="h-4 w-4" />
              {downloading ? 'Gerando pacote Android…' : 'Baixar projeto Android (.ZIP)'}
            </button>

            {downloadedFile && (
              <p className="text-xs text-emerald-400">
                Download iniciado: {downloadedFile}. Siga o arquivo LEIA-ME.md incluso para gerar o app-debug.apk.
              </p>
            )}
            {exportError && (
              <p className="text-xs text-rose-400">{exportError}</p>
            )}
          </div>
        </div>
      </div>

      {/* Step-by-step APK Guide */}
      <div className="border-t border-[#1F2633] pt-8">
        <h3 className="font-display text-lg font-semibold text-slate-100">
          Como transformar o ZIP em arquivo APK
        </h3>
        <div className="mt-4 grid grid-cols-1 gap-6 md:grid-cols-3">
          <div className="space-y-1.5">
            <p className="text-xs font-medium text-sky-400">Passo 1</p>
            <h4 className="text-sm font-semibold text-slate-100">
              Baixe e descompacte
            </h4>
            <p className="text-sm leading-relaxed text-slate-400">
              O ZIP já traz o layout do widget, as cores escolhidas, o código Kotlin e um fluxo automático do GitHub Actions.
            </p>
          </div>
          <div className="space-y-1.5">
            <p className="text-xs font-medium text-sky-400">Passo 2</p>
            <h4 className="text-sm font-semibold text-slate-100">
              Gere o APK
            </h4>
            <p className="text-sm leading-relaxed text-slate-400">
              Suba os arquivos em um repositório no GitHub para baixar o <span className="font-mono text-xs text-slate-200">app-debug.apk</span> pela aba Actions, ou abra no Android Studio e use Build → Build APK(s).
            </p>
          </div>
          <div className="space-y-1.5">
            <p className="text-xs font-medium text-sky-400">Passo 3</p>
            <h4 className="text-sm font-semibold text-slate-100">
              Instale e fixe na tela
            </h4>
            <p className="text-sm leading-relaxed text-slate-400">
              Envie o APK para o celular, toque para instalar e adicione o widget segurando em um espaço vazio da tela inicial.
            </p>
          </div>
        </div>
      </div>

      {/* Live Code Preview */}
      <div className="border-t border-[#1F2633] pt-8">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div className="flex items-center gap-2 text-slate-200">
            <FileCode2 className="h-4 w-4 text-sky-400" />
            <h3 className="text-sm font-semibold">Prévia dos arquivos Android gerados</h3>
          </div>
          <button
            type="button"
            onClick={handleCopyCode}
            className="inline-flex min-h-[36px] items-center gap-1.5 rounded-lg border border-[#262E3D] bg-[#161B24] px-3 text-xs font-medium text-slate-200 hover:border-slate-500 transition-colors"
          >
            {copied ? (
              <>
                <Check className="h-3.5 w-3.5 text-emerald-400" />
                Copiado
              </>
            ) : (
              <>
                <Copy className="h-3.5 w-3.5" />
                Copiar código
              </>
            )}
          </button>
        </div>

        <div className="mt-4 flex flex-wrap gap-1 rounded-lg bg-[#141922] p-1 w-fit">
          {(Object.keys(codeEntries) as CodeTab[]).map((key) => (
            <button
              key={key}
              type="button"
              onClick={() => setActiveCode(key)}
              className={`min-h-[36px] rounded-md px-3 text-xs font-medium transition-colors whitespace-nowrap shrink-0 ${
                activeCode === key
                  ? 'bg-sky-400 text-[#0D1015]'
                  : 'text-slate-300 hover:text-white'
              }`}
            >
              {codeEntries[key].label}
            </button>
          ))}
        </div>

        <div className="mt-3 overflow-hidden rounded-xl border border-[#232A38] bg-[#0B0E13]">
          <div className="border-b border-[#1E2430] px-4 py-2 font-mono text-xs text-slate-400">
            {codeEntries[activeCode].path}
          </div>
          <pre className="max-h-[320px] overflow-auto p-4 font-mono text-xs leading-relaxed text-slate-200">
            <code>{codeEntries[activeCode].content}</code>
          </pre>
        </div>
      </div>
    </section>
  );
};
