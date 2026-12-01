type Sink = (channel: string, payload: unknown) => void;

let sink: Sink = () => undefined;

/** The Electron main process plugs the renderer in here; tests plug in a recorder. */
export function setEventSink(s: Sink) {
  sink = s;
}

export function emit(channel: string, payload: unknown) {
  try {
    sink(channel, payload);
  } catch {
    /* a closed window must never break a backend task */
  }
}
