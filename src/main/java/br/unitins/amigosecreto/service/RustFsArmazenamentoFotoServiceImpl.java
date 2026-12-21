package br.unitins.amigosecreto.service;

import br.unitins.amigosecreto.exception.ArmazenamentoIndisponivelException;
import br.unitins.amigosecreto.exception.ResourceNotFoundException;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import java.util.UUID;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.logging.Logger;
import software.amazon.awssdk.core.ResponseBytes;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.BucketAlreadyExistsException;
import software.amazon.awssdk.services.s3.model.BucketAlreadyOwnedByYouException;
import software.amazon.awssdk.services.s3.model.CreateBucketRequest;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.HeadBucketRequest;
import software.amazon.awssdk.services.s3.model.NoSuchBucketException;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;

@ApplicationScoped
public class RustFsArmazenamentoFotoServiceImpl implements ArmazenamentoFotoService {

    private static final Logger LOG = Logger.getLogger(RustFsArmazenamentoFotoServiceImpl.class);

    @Inject
    S3Client s3Client;

    @ConfigProperty(name = "app.storage.s3.bucket", defaultValue = "amigo-secreto-portfolios")
    String bucket;

    @ConfigProperty(name = "app.storage.max-upload-mb", defaultValue = "5")
    long maxUploadMb;

    private volatile boolean bucketVerificado = false;

    @Override
    public ResultadoUploadFoto uploadFoto(byte[] conteudo, String contentTypeDeclarado) {
        long maxBytes = Math.max(1L, maxUploadMb) * 1024L * 1024L;
        ValidadorImagem.ImagemValidada validada = ValidadorImagem.validar(conteudo, contentTypeDeclarado, maxBytes);

        String objectKey = "portfolios/" + UUID.randomUUID() + "." + validada.extensao();
        try {
            garantirBucket();
            PutObjectRequest request = PutObjectRequest.builder()
                .bucket(bucket)
                .key(objectKey)
                .contentType(validada.contentTypeReal())
                .build();
            s3Client.putObject(request, RequestBody.fromBytes(conteudo));
            return new ResultadoUploadFoto(objectKey, validada.contentTypeReal());
        } catch (Exception ex) {
            LOG.errorf(ex, "Falha ao enviar foto para o armazenamento S3/RustFS (bucket=%s, bytes=%d).", bucket, conteudo.length);
            throw new ArmazenamentoIndisponivelException("Falha ao enviar foto para o armazenamento S3/RustFS.", ex);
        }
    }

    @Override
    public ConteudoFoto baixarFoto(String objectKey, String contentTypeEsperado) {
        if (objectKey == null || objectKey.isBlank()) {
            throw new ResourceNotFoundException("Foto nao encontrada.");
        }
        try {
            GetObjectRequest request = GetObjectRequest.builder()
                .bucket(bucket)
                .key(objectKey)
                .build();
            ResponseBytes<GetObjectResponse> responseBytes = s3Client.getObjectAsBytes(request);
            byte[] bytes = responseBytes.asByteArray();
            String contentType = contentTypeEsperado != null && !contentTypeEsperado.isBlank()
                ? contentTypeEsperado
                : responseBytes.response().contentType();
            if (contentType == null || contentType.isBlank()) {
                ValidadorImagem.ImagemValidada detectada = ValidadorImagem.detectarPorMagicBytes(bytes);
                contentType = detectada != null ? detectada.contentTypeReal() : "application/octet-stream";
            }
            return new ConteudoFoto(bytes, contentType);
        } catch (NoSuchKeyException ex) {
            throw new ResourceNotFoundException("Foto nao encontrada no armazenamento.");
        } catch (S3Exception ex) {
            if (ex.statusCode() == 404) {
                throw new ResourceNotFoundException("Foto nao encontrada no armazenamento.");
            }
            throw new ArmazenamentoIndisponivelException("Falha ao baixar foto do armazenamento.", ex);
        } catch (Exception ex) {
            throw new ArmazenamentoIndisponivelException("Falha ao baixar foto do armazenamento.", ex);
        }
    }

    @Override
    public void excluirFoto(String objectKey) {
        if (objectKey == null || objectKey.isBlank()) {
            return;
        }
        try {
            DeleteObjectRequest request = DeleteObjectRequest.builder()
                .bucket(bucket)
                .key(objectKey)
                .build();
            s3Client.deleteObject(request);
        } catch (Exception ex) {
            LOG.warnf("Nao foi possivel remover objeto antigo '%s' no armazenamento S3/RustFS.", objectKey);
        }
    }

    private void garantirBucket() {
        if (bucketVerificado) {
            return;
        }
        synchronized (this) {
            if (bucketVerificado) {
                return;
            }
            try {
                s3Client.headBucket(HeadBucketRequest.builder().bucket(bucket).build());
            } catch (NoSuchBucketException ex) {
                criarBucketSeguro();
            } catch (S3Exception ex) {
                if (ex.statusCode() == 404) {
                    criarBucketSeguro();
                } else {
                    throw ex;
                }
            }
            bucketVerificado = true;
        }
    }

    private void criarBucketSeguro() {
        try {
            s3Client.createBucket(CreateBucketRequest.builder().bucket(bucket).build());
            LOG.infof("Bucket S3/RustFS '%s' criado automaticamente.", bucket);
        } catch (BucketAlreadyOwnedByYouException | BucketAlreadyExistsException ignored) {
            // Bucket ja existente
        } catch (S3Exception ex) {
            if (ex.statusCode() != 409) {
                throw ex;
            }
        }
    }
}
