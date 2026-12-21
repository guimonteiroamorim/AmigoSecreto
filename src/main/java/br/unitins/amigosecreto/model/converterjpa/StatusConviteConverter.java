package br.unitins.amigosecreto.model.converterjpa;

import br.unitins.amigosecreto.model.StatusConvite;
import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

@Converter(autoApply = true)
public class StatusConviteConverter implements AttributeConverter<StatusConvite, String> {

    @Override
    public String convertToDatabaseColumn(StatusConvite attribute) {
        return attribute == null ? null : attribute.name();
    }

    @Override
    public StatusConvite convertToEntityAttribute(String dbData) {
        return dbData == null ? null : StatusConvite.valueOf(dbData);
    }
}
