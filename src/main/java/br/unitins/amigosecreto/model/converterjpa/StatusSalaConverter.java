package br.unitins.amigosecreto.model.converterjpa;

import br.unitins.amigosecreto.model.StatusSala;
import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

@Converter(autoApply = true)
public class StatusSalaConverter implements AttributeConverter<StatusSala, String> {

    @Override
    public String convertToDatabaseColumn(StatusSala attribute) {
        return attribute == null ? null : attribute.name();
    }

    @Override
    public StatusSala convertToEntityAttribute(String dbData) {
        return dbData == null ? null : StatusSala.valueOf(dbData);
    }
}
