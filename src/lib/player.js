export class TrackPlayer {
  constructor(audio, load, { createURL = URL.createObjectURL, revokeURL = URL.revokeObjectURL, changed = () => {} } = {}) {
    this.audio = audio;
    this.load = load;
    this.createURL = createURL;
    this.revokeURL = revokeURL;
    this.changed = changed;
    this.generation = 0;
    this.url = null;
    this.record = null;
    this.status = 'idle';
    this.message = '';
  }

  emit(status, message = '') { this.status = status; this.message = message; this.changed(this); }

  stop() {
    this.generation++;
    this.controller?.abort();
    this.audio.pause();
    this.audio.removeAttribute('src');
    this.audio.load();
    if (this.url) this.revokeURL(this.url);
    this.url = null;
    this.record = null;
    this.emit('idle');
  }

  async select(record) {
    this.stop();
    const generation = this.generation;
    this.controller = new AbortController();
    this.record = record;
    this.emit('loading');
    try {
      const blob = await this.load(record, this.controller.signal);
      if (generation !== this.generation) return;
      this.url = this.createURL(blob);
      this.audio.src = this.url;
      this.emit('ready');
      await this.resume(generation);
    } catch (error) {
      if (generation === this.generation) this.emit('error', error.message || 'Не удалось загрузить трек');
    }
  }

  async resume(generation = this.generation) {
    if (!this.url) return;
    try {
      await this.audio.play();
      if (generation === this.generation) this.emit('playing');
    } catch (error) {
      if (generation !== this.generation) return;
      if (error.name === 'NotAllowedError') this.emit('ready', 'Трек готов. Нажми кнопку воспроизведения.');
      else this.emit('error', 'Не удалось воспроизвести аудио');
    }
  }

  toggle() {
    if (this.audio.paused) return this.resume();
    this.audio.pause();
    this.emit('paused');
  }
}
