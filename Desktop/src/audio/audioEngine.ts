import {
  computeAutoPreampGainDb,
  EQ_TARGET_FREQUENCIES_HZ,
  type EqState,
  type Track,
} from "@lunaria/core";
import { convertFileSrc } from "@tauri-apps/api/core";
import { getLocalProxyUrl, getStreamProxyUrl } from "../services/onlineApi";

export type AudioEngineListener = (state: {
  isPlaying: boolean;
  currentTime: number;
  duration: number;
}) => void;

export type AudioEngineErrorListener = (message: string) => void;

class AudioEngine {
  private ctx: AudioContext | null = null;
  private audioEl: HTMLAudioElement | null = null;
  private sourceNode: MediaElementAudioSourceNode | null = null;
  private analyser: AnalyserNode | null = null;
  private preampGain: GainNode | null = null;
  private eqFilters: BiquadFilterNode[] = [];
  private freqData: Float32Array | null = null;
  private byteData: Uint8Array | null = null;
  private listeners = new Set<AudioEngineListener>();
  private errorListeners = new Set<AudioEngineErrorListener>();
  private currentTrack: Track | null = null;
  private volume = 0.85;
  private boundTimeUpdate = () => this.notify();
  private boundEnded = () => {
    this.pause();
    this.notify();
  };
  private boundMediaError = () => {
    const code = this.audioEl?.error?.code;
    const detail = this.audioEl?.error?.message;
    const msg =
      code === MediaError.MEDIA_ERR_SRC_NOT_SUPPORTED
        ? "This audio format or file path is not supported."
        : detail?.trim() || "Could not load this track for playback.";
    this.emitError(msg);
    this.notify();
  };

  getAnalyser(): AnalyserNode | null {
    return this.analyser;
  }

  getSampleRate(): number {
    return this.ctx?.sampleRate ?? 44100;
  }

  getFrequencyData(): Float32Array | null {
    if (!this.analyser || !this.freqData) return null;
    this.analyser.getFloatFrequencyData(this.freqData as Float32Array<ArrayBuffer>);
    return this.freqData;
  }

  getByteFrequencyData(): Uint8Array | null {
    if (!this.analyser || !this.byteData) return null;
    this.analyser.getByteFrequencyData(this.byteData as Uint8Array<ArrayBuffer>);
    return this.byteData;
  }

  subscribe(listener: AudioEngineListener): () => void {
    this.listeners.add(listener);
    return () => this.listeners.delete(listener);
  }

  onError(listener: AudioEngineErrorListener): () => void {
    this.errorListeners.add(listener);
    return () => this.errorListeners.delete(listener);
  }

  private emitError(message: string): void {
    this.errorListeners.forEach((l) => l(message));
  }

  private notify(): void {
    const snap = this.getState();
    this.listeners.forEach((l) => l(snap));
  }

  getState() {
    const el = this.audioEl;
    return {
      isPlaying: el ? !el.paused && !el.ended : false,
      currentTime: el?.currentTime ?? 0,
      duration: el?.duration && Number.isFinite(el.duration) ? el.duration : 0,
    };
  }

  getCurrentTrack(): Track | null {
    return this.currentTrack;
  }

  getVolume(): number {
    return this.volume;
  }

  private async resumeContext(): Promise<void> {
    if (!this.ctx) return;
    if (this.ctx.state === "suspended") {
      await this.ctx.resume();
    }
  }

  private async ensureGraph(eq: EqState): Promise<void> {
    if (this.ctx && this.sourceNode) {
      this.applyEq(eq);
      await this.resumeContext();
      return;
    }

    this.ctx = new AudioContext();
    this.audioEl = new Audio();
    this.audioEl.crossOrigin = "anonymous";
    this.audioEl.preload = "auto";
    this.audioEl.addEventListener("timeupdate", this.boundTimeUpdate);
    this.audioEl.addEventListener("ended", this.boundEnded);
    this.audioEl.addEventListener("loadedmetadata", () => this.notify());
    this.audioEl.addEventListener("play", () => this.notify());
    this.audioEl.addEventListener("pause", () => this.notify());
    this.audioEl.addEventListener("error", this.boundMediaError);

    this.sourceNode = this.ctx.createMediaElementSource(this.audioEl);
    this.preampGain = this.ctx.createGain();
    this.analyser = this.ctx.createAnalyser();
    this.analyser.fftSize = 2048;
    this.analyser.smoothingTimeConstant = 0.55;
    this.analyser.minDecibels = -90;
    this.analyser.maxDecibels = -10;
    this.freqData = new Float32Array(this.analyser.frequencyBinCount);
    this.byteData = new Uint8Array(this.analyser.frequencyBinCount);

    this.eqFilters = EQ_TARGET_FREQUENCIES_HZ.map((freq) => {
      const filter = this.ctx!.createBiquadFilter();
      filter.type = "peaking";
      filter.frequency.value = freq;
      filter.Q.value = 1.1;
      filter.gain.value = 0;
      return filter;
    });

    let node: AudioNode = this.sourceNode;
    for (const f of this.eqFilters) {
      node.connect(f);
      node = f;
    }
    node.connect(this.preampGain);
    this.preampGain.connect(this.analyser);
    this.analyser.connect(this.ctx.destination);

    this.applyEq(eq);
    this.setVolume(this.volume);
    await this.resumeContext();
  }

  applyEq(eq: EqState): void {
    if (!this.preampGain) return;
    const auto = computeAutoPreampGainDb(eq);
    const preampDb = eq.enabled ? auto.preampGainDb : 0;
    const preampLinear = eq.enabled ? Math.pow(10, preampDb / 20) : 1;
    this.preampGain.gain.value = preampLinear;
    this.eqFilters.forEach((filter, i) => {
      const band = eq.bands[i];
      filter.gain.value = eq.enabled ? band?.gainDb ?? 0 : 0;
    });
  }

  async loadTrack(track: Track, eq: EqState): Promise<void> {
    await this.ensureGraph(eq);
    if (!this.audioEl) return;

    this.audioEl.crossOrigin = "anonymous";
    if (track.source === "local") {
      try {
        this.audioEl.src = await getLocalProxyUrl(track.ref);
      } catch {
        this.audioEl.src = convertFileSrc(track.ref);
      }
    } else {
      this.audioEl.src = await getStreamProxyUrl(track.ref);
    }
    this.currentTrack = track;
    this.audioEl.load();
    this.notify();
  }

  async play(track?: Track, eq?: EqState): Promise<void> {
    if (track && eq) {
      await this.loadTrack(track, eq);
    }
    if (!this.ctx || !this.audioEl) return;
    await this.resumeContext();
    try {
      await this.audioEl.play();
    } catch (e) {
      const msg = e instanceof Error ? e.message : "Playback failed";
      this.emitError(msg);
      throw e;
    }
    this.notify();
  }

  pause(): void {
    this.audioEl?.pause();
    this.notify();
  }

  toggle(eq: EqState): void {
    const { isPlaying } = this.getState();
    if (isPlaying) this.pause();
    else void this.play(undefined, eq);
  }

  seek(seconds: number): void {
    if (!this.audioEl || !Number.isFinite(seconds)) return;
    this.audioEl.currentTime = Math.max(0, Math.min(seconds, this.audioEl.duration || seconds));
    this.notify();
  }

  setVolume(v: number): void {
    this.volume = Math.max(0, Math.min(1, v));
    if (this.audioEl) this.audioEl.volume = this.volume;
  }
}

export const audioEngine = new AudioEngine();
