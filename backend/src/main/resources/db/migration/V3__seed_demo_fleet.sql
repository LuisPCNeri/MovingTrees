INSERT INTO municipality (name)
VALUES ('demo-municipality')
ON CONFLICT (name) DO NOTHING;

INSERT INTO hub (municipality_id, code, latitude, longitude)
SELECT id, 'central-hub', 38.7223, -9.1393
FROM municipality
WHERE name = 'demo-municipality'
ON CONFLICT (municipality_id, code) DO NOTHING;

INSERT INTO hub (municipality_id, code, latitude, longitude)
SELECT id, 'botanical-hub', 38.7238, -9.1358
FROM municipality
WHERE name = 'demo-municipality'
ON CONFLICT (municipality_id, code) DO NOTHING;

INSERT INTO vehicle (serial, municipality_id, hub_id, battery_capacity_wh)
SELECT vehicle.serial, municipality.id, hub.id, vehicle.battery_capacity_wh
FROM (
    VALUES
        ('MT-EB-01', 'central-hub', 450),
        ('MT-EB-02', 'central-hub', 475),
        ('MT-EB-03', 'central-hub', 500),
        ('MT-EB-04', 'central-hub', 525),
        ('MT-EB-05', 'central-hub', 550),
        ('MT-EB-06', 'central-hub', 575),
        ('MT-EB-07', 'central-hub', 600),
        ('MT-EB-08', 'central-hub', 625),
        ('MT-EB-09', 'central-hub', 650),
        ('MT-EB-10', 'central-hub', 675),
        ('MT-CB-01', 'botanical-hub', 700),
        ('MT-CB-02', 'botanical-hub', 725),
        ('MT-CB-03', 'botanical-hub', 750),
        ('MT-CB-04', 'botanical-hub', 775),
        ('MT-CB-05', 'botanical-hub', 800),
        ('MT-CB-06', 'botanical-hub', 825),
        ('MT-CB-07', 'botanical-hub', 850),
        ('MT-CB-08', 'botanical-hub', 875),
        ('MT-CB-09', 'botanical-hub', 900),
        ('MT-CB-10', 'botanical-hub', 925)
) AS vehicle(serial, hub_code, battery_capacity_wh)
JOIN municipality ON municipality.name = 'demo-municipality'
JOIN hub ON hub.municipality_id = municipality.id
    AND hub.code = vehicle.hub_code
ON CONFLICT (serial) DO NOTHING;
