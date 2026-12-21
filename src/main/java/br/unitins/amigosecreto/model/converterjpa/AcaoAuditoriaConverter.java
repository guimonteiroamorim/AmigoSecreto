package br.unitins.amigosecreto.model.converterjpa;

import br.unitins.amigosecreto.model.AcaoAuditoria;
import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

@Converter(autoApply = true)
public class AcaoAuditoriaConverter implements AttributeConverter<AcaoAuditoria, String> {

    @Override
    public String convertToDatabaseColumn(AcaoAuditoria attribute) {
        return attribute == null ? null : attribute.name();
    }

    @Override
    public AcaoAuditoria convertToEntityAttribute(String dbData) {
        return dbData == null ? null : AcaoAuditoria.valueOf(dbData);
    }
}
