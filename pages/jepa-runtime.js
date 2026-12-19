// Requires a locally supplied ONNX Runtime Web distribution.
const SHA256 = "7b7899b4179f819a254614eaa5bf8a1cbfd2dd08a2f28b7316768fc2725f00ce";
export async function openPredictor(ort, file) {
  const bytes = await file.arrayBuffer();
  const hash = Array.from(new Uint8Array(await crypto.subtle.digest("SHA-256", bytes)), b => b.toString(16).padStart(2,"0")).join("");
  if (hash !== SHA256) throw new Error("Modèle non qualifié ou corrompu");
  const session = await ort.InferenceSession.create(bytes, {executionProviders:["wasm"]});
  return {
    async predict(state, action) {
      if (!(state instanceof Float32Array) || state.length !== 576 ||
          !(action instanceof Float32Array) || action.length !== 30 ||
          !state.every(Number.isFinite) || !action.every(Number.isFinite))
        throw new Error("Historique invalide");
      const result = await session.run({
        state: new ort.Tensor("float32", state, [1,3,192]),
        action: new ort.Tensor("float32", action, [1,3,10])
      });
      const p = result.prediction;
      if (!p || p.dims.length !== 2 || p.dims[0] !== 1 || p.dims[1] !== 192 || !p.data.every(Number.isFinite))
        throw new Error("Prédiction invalide");
      return p.data;
    },
    async close() { await session.release(); }
  };
}
