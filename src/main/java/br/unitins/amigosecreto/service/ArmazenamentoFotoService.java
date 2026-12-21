package br.unitins.amigosecreto.service;

public interface ArmazenamentoFotoService {

    record ResultadoUploadFoto(String objectKey, String contentType) {}

    record ConteudoFoto(byte[] bytes, String contentType) {}

    ResultadoUploadFoto uploadFoto(byte[] conteudo, String contentTypeDeclarado);

    ConteudoFoto baixarFoto(String objectKey, String contentTypeEsperado);

    void excluirFoto(String objectKey);
}
