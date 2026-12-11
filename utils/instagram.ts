import {
  NativeModules,
  NativeEventEmitter,
  Platform,
} from "react-native";

const motor = NativeModules.SocialDownloader;

export type ResultadoDownload = {
  uri: string;
  nome: string;
  tamanho: number;
};

export type ProgressoDownload = {
  nome: string;
  progresso: number;
};

function verificarMotor() {
  if (Platform.OS !== "android" || !motor) {
    throw new Error(
      "Mecanismo de download indisponível."
    );
  }
}

export async function inicializarMotor() {
  verificarMotor();

  return motor.inicializar();
}

export async function baixarInstagram(
  link: string,
  nome: string
): Promise<ResultadoDownload> {
  verificarMotor();

  const url = new URL(link.trim());

  if (
    url.protocol !== "https:" ||
    !(
      url.hostname === "instagram.com" ||
      url.hostname.endsWith(".instagram.com")
    )
  ) {
    throw new Error("Link do Instagram inválido.");
  }

  return motor.baixarVideo(url.href, nome);
}

export function observarProgressoInstagram(
  callback: (evento: ProgressoDownload) => void
) {
  verificarMotor();

  const emissor = new NativeEventEmitter(motor);

const inscricao = emissor.addListener(
  "SocialDownloadProgresso",
  (evento: unknown) => {
    callback(evento as ProgressoDownload);
  }
);

  return () => inscricao.remove();
}