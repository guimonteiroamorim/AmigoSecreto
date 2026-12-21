package br.unitins.amigosecreto.model.converterjpa;

import br.unitins.amigosecreto.model.CanalLembrete;
import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

@Converter(autoApply = true)
public class CanalLembreteConverter implements AttributeConverter<CanalLembrete, String> {

    @Override
    public String convertToDatabaseColumn(CanalLembrete attribute) {
        return attribute == null ? null : attribute.name();
    }

    @Override
    public CanalLembrete convertToEntityAttribute(String dbData) {
        return dbData == null ? null : CanalLembrete.valueOf(dbData);
    }
}
