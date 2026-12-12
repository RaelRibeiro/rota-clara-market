UPDATE product
SET name = CASE WHEN product.name = demo.old_name THEN demo.new_name ELSE product.name END,
    category = CASE WHEN product.category = demo.old_category THEN demo.new_category ELSE product.category END,
    description = CASE WHEN product.description = demo.old_description THEN demo.new_description ELSE product.description END
FROM (VALUES
    ('tent', 'Barraca de camping', 'Camping tent', 'Camping', 'Camping',
     'Abrigo portátil para montar a base da viagem.', 'A portable shelter for setting up camp.'),
    ('backpack', 'Mochila de trilha', 'Hiking backpack', 'Trilha', 'Hiking',
     'Mochila para organizar o equipamento e levar uma muda de roupa.', 'A backpack for organizing gear and carrying a change of clothes.'),
    ('lantern', 'Lanterna de camping', 'Camping lantern', 'Camping', 'Camping',
     'Iluminação portátil para o acampamento depois do pôr do sol.', 'Portable lighting for the campsite after sunset.'),
    ('bottle', 'Garrafa reutilizável', 'Reusable water bottle', 'Hidratação', 'Hydration',
     'Garrafa para levar água na mochila e reabastecer durante o percurso.', 'A refillable bottle that fits in your backpack.')
) AS demo(sku, old_name, new_name, old_category, new_category, old_description, new_description)
WHERE product.sku = demo.sku;
