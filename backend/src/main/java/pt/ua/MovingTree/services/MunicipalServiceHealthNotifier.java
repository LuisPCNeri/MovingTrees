package pt.ua.MovingTree.services;

import pt.ua.MovingTree.entities.MunicipalServiceAlert;

public interface MunicipalServiceHealthNotifier {
    void notifyAdministrators(MunicipalServiceAlert alert);
}
